package com.clevermsg.core;

import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

/**
 * Loads the admin-controlled {@code config.yml}. Works on both Velocity and
 * Paper/Purpur (SnakeYAML is bundled on both). Everything in this file is the
 * only place MiniMessage is ever parsed - never player input.
 */
public final class CleverConfig {

    public enum PrefixParser { LEGACY, MINIMESSAGE, NONE }

    private static final String DEFAULT_SENT =
            "<dark_gray>[</dark_gray><gradient:#38bdf8:#818cf8><bold>me</bold></gradient><dark_gray> \u00bb </dark_gray><gradient:#7dd3fc:#a5b4fc><target></gradient><dark_gray>]</dark_gray> <white><message></white>";
    private static final String DEFAULT_RECEIVED =
            "<dark_gray>[</dark_gray><gradient:#e879f9:#f472b6><bold><sender></bold></gradient><dark_gray> \u00bb </dark_gray><gradient:#f0abfc:#fbcfe8>me</gradient><dark_gray>]</dark_gray> <white><message></white>";
    private static final String DEFAULT_SOCIALSPY =
            "<dark_gray>[</dark_gray><gradient:#fda4af:#f43f5e><bold>spy</bold></gradient><dark_gray>]</dark_gray> <gradient:#fda4af:#fb7185><sender></gradient><dark_gray> \u00bb </dark_gray><gradient:#fda4af:#fb7185><target></gradient><dark_gray>:</dark_gray> <gray><message></gray>";

    private final Path configFile;
    private final CoreLogger logger;

    private volatile String sentFormat = DEFAULT_SENT;
    private volatile String receivedFormat = DEFAULT_RECEIVED;
    private volatile String socialSpyFormat = DEFAULT_SOCIALSPY;

    private volatile String playerNotFound = "<red>That player is not online.</red>";
    private volatile String cannotMessageSelf = "<red>You cannot message yourself.</red>";
    private volatile String targetToggledOff = "<red><target> has private messages turned off.</red>";
    private volatile String toggleOn = "<green>Private messages are now <white>enabled</white>.</green>";
    private volatile String toggleOff = "<yellow>Private messages are now <white>disabled</white>. Use <white>/msgtoggle</white> to re-enable.</yellow>";
    private volatile String noReplyTarget = "<red>You have nobody to reply to yet. Use <white>/msg <player> <message></white> first.</red>";
    private volatile String replyTargetOffline = "<red>That player is no longer online.</red>";
    private volatile String socialSpyOn = "<green>Social spy <white>enabled</white>. You will see other players' private messages.</green>";
    private volatile String socialSpyOff = "<yellow>Social spy <white>disabled</white>.</yellow>";
    private volatile String noPermission = "<red>You do not have permission to use this command.</red>";
    private volatile String usageMsg = "<yellow>Usage: <white>/msg <player> <message></white></yellow>";
    private volatile String usageReply = "<yellow>Usage: <white>/r <message></white></yellow>";
    private volatile String messageTooLong = "<red>Your message is too long (max <limit> characters).</red>";
    private volatile String reloadSuccess = "<green>CleverMSG configuration reloaded.</green>";
    private volatile String reloadFailure = "<red>Failed to reload config.yml - see console. Keeping previous configuration.</red>";
    private volatile String rateLimited = "<red>You are sending messages too fast - please wait a moment.</red>";
    private volatile String targetIgnoringYou = "<red><target> is not accepting messages from you.</red>";
    private volatile String ignoreAdded = "<green>You will no longer see private messages from <white><target></white>.</green>";
    private volatile String ignoreRemoved = "<green>You will now see private messages from <white><target></white> again.</green>";
    private volatile String ignoreSelf = "<red>You cannot ignore yourself.</red>";
    private volatile String ignoreListEmpty = "<gray>You are not ignoring anyone.</gray>";
    private volatile String ignoreList = "<gray>Ignored: <white><targets></white></gray>";

    private volatile boolean prefixEnabled = true;
    private volatile PrefixParser prefixParser = PrefixParser.LEGACY;
    private volatile boolean allowConsole = true;
    private volatile boolean persistToggles = true;
    private volatile boolean consoleSocialSpy = false;
    private volatile int maxMessageLength = 512;
    private volatile boolean rateLimitEnabled = true;
    private volatile int rateLimitCooldownMs = 750;

    public CleverConfig(Path configFile, CoreLogger logger) {
        this.configFile = configFile;
        this.logger = logger;
    }

    @SuppressWarnings("unchecked")
    public void load() throws IOException {
        if (!Files.exists(configFile)) {
            copyDefault();
        }
        if (Files.size(configFile) > 2_000_000L) {
            throw new IOException("config.yml exceeds 2 MB (corrupt or planted?); refusing to load it.");
        }
        String content = Files.readString(configFile);
        Object parsed = new Yaml().load(content);
        Map<String, Object> root = parsed instanceof Map ? (Map<String, Object>) parsed : Map.of();

        Map<String, Object> formats = section(root, "formats");
        Map<String, Object> messages = section(root, "messages");
        Map<String, Object> lp = section(root, "luckperms");
        Map<String, Object> settings = section(root, "settings");

        sentFormat = getString(formats, "sent", DEFAULT_SENT);
        receivedFormat = getString(formats, "received", DEFAULT_RECEIVED);
        socialSpyFormat = getString(formats, "socialspy", DEFAULT_SOCIALSPY);

        playerNotFound = getString(messages, "player-not-found", playerNotFound);
        cannotMessageSelf = getString(messages, "cannot-message-self", cannotMessageSelf);
        targetToggledOff = getString(messages, "target-toggled-off", targetToggledOff);
        toggleOn = getString(messages, "toggle-on", toggleOn);
        toggleOff = getString(messages, "toggle-off", toggleOff);
        noReplyTarget = getString(messages, "no-reply-target", noReplyTarget);
        replyTargetOffline = getString(messages, "reply-target-offline", replyTargetOffline);
        socialSpyOn = getString(messages, "socialspy-on", socialSpyOn);
        socialSpyOff = getString(messages, "socialspy-off", socialSpyOff);
        noPermission = getString(messages, "no-permission", noPermission);
        usageMsg = getString(messages, "usage-msg", usageMsg);
        usageReply = getString(messages, "usage-reply", usageReply);
        messageTooLong = getString(messages, "message-too-long", messageTooLong);
        reloadSuccess = getString(messages, "reload-success", reloadSuccess);
        reloadFailure = getString(messages, "reload-failure", reloadFailure);
        rateLimited = getString(messages, "rate-limited", rateLimited);
        targetIgnoringYou = getString(messages, "target-ignoring-you", targetIgnoringYou);
        ignoreAdded = getString(messages, "ignore-added", ignoreAdded);
        ignoreRemoved = getString(messages, "ignore-removed", ignoreRemoved);
        ignoreSelf = getString(messages, "ignore-self", ignoreSelf);
        ignoreListEmpty = getString(messages, "ignore-list-empty", ignoreListEmpty);
        ignoreList = getString(messages, "ignore-list", ignoreList);

        prefixEnabled = getBoolean(lp, "prefix-enabled", true);
        String parser = getString(lp, "prefix-parser", "legacy");
        try {
            prefixParser = PrefixParser.valueOf(parser.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            logger.warn("Unknown luckperms.prefix-parser '" + parser + "', falling back to LEGACY.");
            prefixParser = PrefixParser.LEGACY;
        }

        allowConsole = getBoolean(settings, "allow-console", true);
        persistToggles = getBoolean(settings, "persist-toggles", true);
        consoleSocialSpy = getBoolean(settings, "console-social-spy", false);
        maxMessageLength = Math.max(0, getInt(settings, "max-message-length", 512));
        rateLimitEnabled = getBoolean(settings, "rate-limit-enabled", true);
        rateLimitCooldownMs = Math.max(0, getInt(settings, "rate-limit-cooldown-ms", 750));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> section(Map<String, Object> root, String key) {
        Object value = root.get(key);
        return value instanceof Map ? (Map<String, Object>) value : Map.of();
    }

    private String getString(Map<String, Object> section, String key, String def) {
        Object value = section.get(key);
        return value == null ? def : value.toString();
    }

    private boolean getBoolean(Map<String, Object> section, String key, boolean def) {
        Object value = section.get(key);
        if (value instanceof Boolean b) {
            return b;
        }
        if (value != null) {
            return Boolean.parseBoolean(value.toString());
        }
        return def;
    }

    private int getInt(Map<String, Object> section, String key, int def) {
        Object value = section.get(key);
        if (value instanceof Number n) {
            return n.intValue();
        }
        if (value != null) {
            try {
                return Integer.parseInt(value.toString().trim());
            } catch (NumberFormatException e) {
                logger.warn("Invalid integer for '" + key + "': " + value + "; using " + def);
            }
        }
        return def;
    }

    private void copyDefault() throws IOException {
        try (InputStream in = CleverConfig.class.getResourceAsStream("/config.yml")) {
            if (in == null) {
                throw new IOException("Default config.yml missing from plugin jar.");
            }
            Files.copy(in, configFile, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Convenience for platforms: writes the bundled default config next to itself if missing. */
    public static void ensureDataDir(Path dir) throws IOException {
        Files.createDirectories(dir);
    }

    public String sentFormat() { return sentFormat; }
    public String receivedFormat() { return receivedFormat; }
    public String socialSpyFormat() { return socialSpyFormat; }

    public String playerNotFound() { return playerNotFound; }
    public String cannotMessageSelf() { return cannotMessageSelf; }
    public String targetToggledOff() { return targetToggledOff; }
    public String toggleOn() { return toggleOn; }
    public String toggleOff() { return toggleOff; }
    public String noReplyTarget() { return noReplyTarget; }
    public String replyTargetOffline() { return replyTargetOffline; }
    public String socialSpyOn() { return socialSpyOn; }
    public String socialSpyOff() { return socialSpyOff; }
    public String noPermission() { return noPermission; }
    public String usageMsg() { return usageMsg; }
    public String usageReply() { return usageReply; }
    public String messageTooLong() { return messageTooLong; }
    public String reloadSuccess() { return reloadSuccess; }
    public String reloadFailure() { return reloadFailure; }
    public String rateLimited() { return rateLimited; }
    public String targetIgnoringYou() { return targetIgnoringYou; }
    public String ignoreAdded() { return ignoreAdded; }
    public String ignoreRemoved() { return ignoreRemoved; }
    public String ignoreSelf() { return ignoreSelf; }
    public String ignoreListEmpty() { return ignoreListEmpty; }
    public String ignoreList() { return ignoreList; }

    public boolean prefixEnabled() { return prefixEnabled; }
    public PrefixParser prefixParser() { return prefixParser; }
    public boolean allowConsole() { return allowConsole; }
    public boolean persistToggles() { return persistToggles; }
    public boolean consoleSocialSpy() { return consoleSocialSpy; }
    public int maxMessageLength() { return maxMessageLength; }
    public boolean rateLimitEnabled() { return rateLimitEnabled; }
    public int rateLimitCooldownMs() { return rateLimitCooldownMs; }
}
