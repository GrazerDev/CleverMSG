package com.clevermsg.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Core private-messaging engine shared by the Velocity and Paper/Purpur modules.
 *
 * <p><b>Security model:</b> the only text ever fed to {@link MiniMessage} for a chat
 * line is the admin-controlled format string from config.yml. Every piece of
 * player-controlled data - the message body, player names - is injected via
 * {@link Placeholder#unparsed} (or {@link Component#text}), so any markup a player
 * types ({@code <click>}, {@code <hover>}, {@code <insertion>}, ...) renders as inert
 * literal text. Admin-controlled formats may still use MiniMessage tags.</p>
 *
 * <p><b>Scale notes (500+ player networks):</b> lookups are O(1) (player maps,
 * concurrent hash structures, no per-message scans), the social-spy line is only
 * rendered when at least one spy is online, per-player rate limiting and
 * disconnect cleanup keep the maps bounded, and LuckPerms prefix reads go through
 * LuckPerms' own cached metadata.</p>
 */
public final class CleverMsgEngine {

    /** Conversation-tracker key for the console as a reply target. */
    private static final String CONSOLE_KEY = "CONSOLE";

    private final Platform platform;
    private final CoreLogger logger;
    private final CleverConfig config;
    @Nullable
    private final LuckPermsHook luckPerms;
    private final ToggleStore toggleStore;
    private final IgnoreStore ignoreStore;

    /** key = sender (player UUID string, or "CONSOLE") -> last conversation partner. */
    private final Map<String, PartnerRef> lastPartner = new ConcurrentHashMap<>();
    /** UUIDs of players who have toggled private messages off (persisted). */
    private final Set<UUID> toggledOff = ConcurrentHashMap.newKeySet();
    /** UUIDs of players currently with social spy enabled. */
    private final Set<UUID> socialSpies = ConcurrentHashMap.newKeySet();
    /** owner UUID -> { ignored UUID -> last known name } (persisted). */
    private final Map<UUID, Map<UUID, String>> ignoredPlayers = new ConcurrentHashMap<>();
    /** source key -> epoch millis of the last accepted message (rate limiting). */
    private final Map<String, Long> lastMessageAt = new ConcurrentHashMap<>();

    private record PartnerRef(String key, String name) {}

    public CleverMsgEngine(Platform platform, CoreLogger logger, CleverConfig config,
                           @Nullable LuckPermsHook luckPerms, Path togglesFile, Path ignoresFile) {
        this.platform = platform;
        this.logger = logger;
        this.config = config;
        this.luckPerms = luckPerms;
        this.toggleStore = new ToggleStore(togglesFile, logger);
        this.ignoreStore = new IgnoreStore(ignoresFile, logger);
    }

    // ------------------------------------------------------------------ /msg

    public void sendMessage(Messenger source, String targetName, String rawMessage) {
        if (source.isConsole() && !config.allowConsole()) {
            source.sendMessage(plain(config.noPermission()));
            return;
        }
        if (!checkLength(source, rawMessage)) {
            return;
        }
        if (!checkRateLimit(source)) {
            return;
        }

        Messenger target = platform.findPlayer(targetName);
        if (target == null) {
            send(source, config.playerNotFound(), Map.of("target", targetName));
            return;
        }
        String senderName = source.name();

        if (!source.isConsole() && source.uuid().equals(target.uuid())) {
            send(source, config.cannotMessageSelf(), Map.of());
            return;
        }
        if (isBlockedFor(target, source)) {
            send(source, config.targetToggledOff(), Map.of("target", target.name()));
            return;
        }
        if (!source.isConsole() && isIgnoring(target, source)) {
            send(source, config.targetIgnoringYou(), Map.of("target", target.name()));
            return;
        }

        deliver(source, senderName, target, rawMessage);
    }

    // ------------------------------------------------------------------ /r

    public void reply(Messenger source, String rawMessage) {
        if (source.isConsole() && !config.allowConsole()) {
            source.sendMessage(plain(config.noPermission()));
            return;
        }
        if (!checkLength(source, rawMessage)) {
            return;
        }
        if (!checkRateLimit(source)) {
            return;
        }

        String key = sourceKey(source);
        PartnerRef partner = lastPartner.get(key);
        if (partner == null) {
            send(source, config.noReplyTarget(), Map.of());
            return;
        }

        String senderName = source.name();

        if (CONSOLE_KEY.equals(partner.key())) {
            deliverToConsole(source, senderName, rawMessage);
            return;
        }

        Messenger target = null;
        try {
            target = platform.findPlayer(UUID.fromString(partner.key()));
        } catch (IllegalArgumentException ignored) {
            // treated as nobody to reply to
        }
        if (target == null) {
            send(source, config.replyTargetOffline(), Map.of());
            return;
        }
        if (isBlockedFor(target, source)) {
            send(source, config.targetToggledOff(), Map.of("target", target.name()));
            return;
        }
        if (!source.isConsole() && isIgnoring(target, source)) {
            send(source, config.targetIgnoringYou(), Map.of("target", target.name()));
            return;
        }

        deliver(source, senderName, target, rawMessage);
    }

    // ------------------------------------------------------------- delivery

    private void deliver(Messenger source, String senderName, Messenger target, String rawMessage) {
        String targetName = target.name();

        Component senderPrefix = source.isConsole() ? Component.empty() : prefixFor(source.uuid());
        Component targetPrefix = target.uuid() == null ? Component.empty() : prefixFor(target.uuid());

        Component outgoing = render(config.sentFormat(), senderName, targetName, senderPrefix, targetPrefix, rawMessage);
        Component incoming = render(config.receivedFormat(), senderName, targetName, senderPrefix, targetPrefix, rawMessage);

        source.sendMessage(outgoing);
        target.sendMessage(incoming);

        forwardToSocialSpies(source, senderName, target, targetName, senderPrefix, targetPrefix, rawMessage);

        String senderKey = sourceKey(source);
        String targetKey = target.uuid() == null ? CONSOLE_KEY : target.uuid().toString();
        PartnerRef senderRef = new PartnerRef(senderKey, senderName);
        PartnerRef targetRef = new PartnerRef(targetKey, targetName);
        lastPartner.put(senderKey, targetRef);
        lastPartner.put(targetKey, senderRef);
    }

    private void deliverToConsole(Messenger source, String senderName, String rawMessage) {
        String key = sourceKey(source);
        Messenger console = platform.console();
        Component senderPrefix = source.isConsole() ? Component.empty() : prefixFor(source.uuid());

        Component outgoing = render(config.sentFormat(), senderName, "Console", senderPrefix, Component.empty(), rawMessage);
        Component incoming = render(config.receivedFormat(), senderName, "Console", senderPrefix, Component.empty(), rawMessage);

        source.sendMessage(outgoing);
        console.sendMessage(incoming);

        PartnerRef consoleRef = new PartnerRef(CONSOLE_KEY, "Console");
        lastPartner.put(key, consoleRef);
        lastPartner.put(CONSOLE_KEY, new PartnerRef(key, senderName));

        if (config.consoleSocialSpy()) {
            Component spyLine = render(config.socialSpyFormat(), senderName, "Console", senderPrefix, Component.empty(), rawMessage);
            console.sendMessage(spyLine);
        }
    }

    private void forwardToSocialSpies(Messenger source, String senderName,
                                      Messenger target, String targetName,
                                      Component senderPrefix, Component targetPrefix,
                                      String rawMessage) {
        boolean consoleSpy = config.consoleSocialSpy();
        if (socialSpies.isEmpty() && !consoleSpy) {
            return; // nobody listening - do not render the spy line at all
        }
        Component spyLine = null;
        if (!socialSpies.isEmpty()) {
            for (Messenger online : platform.onlinePlayers()) {
                UUID uuid = online.uuid();
                if (uuid == null || !socialSpies.contains(uuid)) {
                    continue;
                }
                boolean involved = (target.uuid() != null && uuid.equals(target.uuid()))
                        || (!source.isConsole() && source.uuid() != null && uuid.equals(source.uuid()));
                if (involved) {
                    continue; // they already see the real message
                }
                if (!hasSpyPermission(online)) {
                    continue; // permission revoked since they toggled spy on
                }
                if (spyLine == null) {
                    spyLine = render(config.socialSpyFormat(), senderName, targetName, senderPrefix, targetPrefix, rawMessage);
                }
                online.sendMessage(spyLine);
            }
        }
        if (consoleSpy) {
            if (spyLine == null) {
                spyLine = render(config.socialSpyFormat(), senderName, targetName, senderPrefix, targetPrefix, rawMessage);
            }
            platform.console().sendMessage(spyLine);
        }
    }

    private boolean hasSpyPermission(Messenger messenger) {
        try {
            return messenger.hasPermission("clevermsg.socialspy");
        } catch (Throwable t) {
            return false; // fail closed: a misbehaving permission plugin must not leak private messages
        }
    }

    // -------------------------------------------------------------- helpers

    private boolean checkLength(Messenger source, String rawMessage) {
        int limit = config.maxMessageLength();
        if (limit > 0 && rawMessage.length() > limit) {
            String replaced = config.messageTooLong().replace("<limit>", Integer.toString(limit));
            source.sendMessage(plain(replaced));
            return false;
        }
        return true;
    }

    /**
     * Per-player cooldown between messages. Console and holders of
     * {@code clevermsg.bypass-ratelimit} are exempt. Fails open for the
     * rate limit itself (a permission-check error just means no bypass).
     */
    private boolean checkRateLimit(Messenger source) {
        if (!config.rateLimitEnabled() || source.isConsole()) {
            return true;
        }
        int cooldown = config.rateLimitCooldownMs();
        if (cooldown <= 0) {
            return true;
        }
        try {
            if (source.hasPermission("clevermsg.bypass-ratelimit")) {
                return true;
            }
        } catch (Throwable ignored) {
            // no bypass on error
        }
        long now = System.currentTimeMillis();
        String key = source.uuid() != null ? source.uuid().toString() : sourceKey(source);
        Long last = lastMessageAt.get(key);
        if (last != null && now - last < cooldown) {
            send(source, config.rateLimited(), Map.of());
            return false;
        }
        lastMessageAt.put(key, now);
        return true;
    }

    /** A target is blocked if they toggled PMs off and the sender has no bypass permission. Console always bypasses. */
    private boolean isBlockedFor(Messenger target, Messenger source) {
        UUID uuid = target.uuid();
        if (uuid == null || !toggledOff.contains(uuid)) {
            return false;
        }
        return !source.isConsole() && !source.hasPermission("clevermsg.bypass-toggle");
    }

    /** {@code target} is ignoring {@code source}. Console senders are never ignored. */
    private boolean isIgnoring(Messenger target, Messenger source) {
        if (target.uuid() == null || source.uuid() == null) {
            return false;
        }
        Map<UUID, String> list = ignoredPlayers.get(target.uuid());
        return list != null && list.containsKey(source.uuid());
    }

    private String sourceKey(Messenger source) {
        return source.isConsole() || source.uuid() == null ? CONSOLE_KEY : source.uuid().toString();
    }

    public boolean toggle(UUID uuid) {
        boolean nowOff = toggledOff.add(uuid);
        if (!nowOff) {
            toggledOff.remove(uuid);
            persistToggles();
            return false; // now receiving again
        }
        persistToggles();
        return true; // now blocking
    }

    public boolean toggleSocialSpy(UUID uuid) {
        if (socialSpies.contains(uuid)) {
            socialSpies.remove(uuid);
            return false;
        }
        socialSpies.add(uuid);
        return true;
    }

    /**
     * Toggles {@code owner}'s personal ignore of {@code target}. Names are stored so
     * {@code /msgignore list} stays readable after the target logs off.
     *
     * @return true if the target is now ignored, false if un-ignored
     */
    public boolean toggleIgnore(UUID owner, UUID target, String targetName) {
        Map<UUID, String> list = ignoredPlayers.computeIfAbsent(owner, k -> new ConcurrentHashMap<>());
        String removed = list.remove(target);
        boolean nowIgnored;
        if (removed != null) {
            if (list.isEmpty()) {
                ignoredPlayers.remove(owner, list);
            }
            nowIgnored = false;
        } else {
            list.put(target, targetName);
            nowIgnored = true;
        }
        persistIgnores();
        return nowIgnored;
    }

    /** Names of everyone {@code owner} is ignoring, sorted case-insensitively. */
    public List<String> ignoreList(UUID owner) {
        Map<UUID, String> list = ignoredPlayers.get(owner);
        if (list == null || list.isEmpty()) {
            return List.of();
        }
        return list.values().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    /** Cleans up transient per-session state when a player leaves. */
    public void handleDisconnect(UUID uuid) {
        socialSpies.remove(uuid);
        String key = uuid.toString();
        lastPartner.remove(key);
        lastMessageAt.remove(key);
        // Entries pointing at the disconnecting player are kept so the other
        // side's /r still gets the friendly "no longer online" message.
    }

    public boolean isToggledOff(UUID uuid) {
        return toggledOff.contains(uuid);
    }

    public boolean isIgnoring(UUID owner, UUID target) {
        Map<UUID, String> list = ignoredPlayers.get(owner);
        return list != null && list.containsKey(target);
    }

    // ------------------------------------------------------------ rendering

    /**
     * Renders an admin-controlled MiniMessage format string. All player-controlled
     * values are inserted via unparsed/component placeholders and can never produce
     * clickable elements.
     */
    private Component render(String format, String sender, String target,
                             Component senderPrefix, Component targetPrefix, String rawMessage) {
        TagResolver resolver = TagResolver.builder()
                .resolver(Placeholder.unparsed("sender", sender))
                .resolver(Placeholder.unparsed("target", target))
                .resolver(Placeholder.unparsed("message", rawMessage))
                .resolver(Placeholder.component("sender_prefix", senderPrefix))
                .resolver(Placeholder.component("target_prefix", targetPrefix))
                .build();
        return renderWithResolver(format, resolver, rawMessage);
    }

    private Component renderWithResolver(String format, TagResolver resolver, @Nullable String fallbackText) {
        try {
            return MiniMessage.miniMessage().deserialize(format, resolver);
        } catch (Exception e) {
            logger.error("Malformed MiniMessage in config format; rendering literally. Format='" + format
                    + "' Error=" + e.getMessage());
            return Component.text(fallbackText != null ? fallbackText : stripTags(format));
        }
    }

    private Component plain(String miniMessage) {
        try {
            return MiniMessage.miniMessage().deserialize(miniMessage);
        } catch (Exception e) {
            return Component.text(miniMessage);
        }
    }

    private void send(Messenger source, String format, Map<String, String> unparsed) {
        sendFormatted(source, format, unparsed);
    }

    /**
     * Sends a config-format message with unparsed (literal) placeholders substituted.
     * Public so platform command handlers can reuse the same safe rendering path
     * instead of deserializing config strings themselves.
     */
    public void sendFormatted(Messenger to, String format, Map<String, String> unparsed) {
        TagResolver.Builder builder = TagResolver.builder();
        for (Map.Entry<String, String> entry : unparsed.entrySet()) {
            builder.resolver(Placeholder.unparsed(entry.getKey(), entry.getValue()));
        }
        try {
            to.sendMessage(MiniMessage.miniMessage().deserialize(format, builder.build()));
        } catch (Exception e) {
            logger.error("Malformed MiniMessage in config message; rendering literally. Error=" + e.getMessage());
            to.sendMessage(Component.text(stripTags(format)));
        }
    }

    private Component prefixFor(@Nullable UUID uuid) {
        if (luckPerms == null || !config.prefixEnabled() || uuid == null) {
            return Component.empty();
        }
        String raw = luckPerms.prefix(uuid);
        if (raw == null || raw.isBlank()) {
            return Component.empty();
        }
        return switch (config.prefixParser()) {
            case LEGACY -> LegacyComponentSerializer.legacyAmpersand().deserialize(raw);
            case MINIMESSAGE -> {
                try {
                    yield MiniMessage.miniMessage().deserialize(raw);
                } catch (Exception e) {
                    yield Component.text(raw);
                }
            }
            case NONE -> Component.text(raw);
        };
    }

    private static String stripTags(String input) {
        return input.replaceAll("<[^>]*>", "");
    }

    // ---------------------------------------------------------- persistence

    public void loadToggles() {
        if (!config.persistToggles()) {
            return;
        }
        toggleStore.loadInto(toggledOff);
        if (!toggledOff.isEmpty()) {
            logger.info("Loaded " + toggledOff.size() + " toggled-off player(s) from toggles.json.");
        }
    }

    public void loadIgnores() {
        if (!config.persistToggles()) {
            return;
        }
        ignoreStore.loadInto(ignoredPlayers);
        if (!ignoredPlayers.isEmpty()) {
            logger.info("Loaded ignore list(s) for " + ignoredPlayers.size() + " player(s) from ignores.json.");
        }
    }

    /** Synchronous save, intended for shutdown. */
    public void saveToggles() {
        if (config.persistToggles()) {
            toggleStore.save(toggledOff);
            ignoreStore.save(ignoredPlayers);
        }
    }

    private void persistToggles() {
        if (config.persistToggles()) {
            toggleStore.save(toggledOff);
        }
    }

    private void persistIgnores() {
        if (config.persistToggles()) {
            ignoreStore.save(ignoredPlayers);
        }
    }
}
