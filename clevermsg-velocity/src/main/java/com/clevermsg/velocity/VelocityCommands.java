package com.clevermsg.velocity;

import com.clevermsg.core.CleverConfig;
import com.clevermsg.core.CleverMsgEngine;
import com.clevermsg.core.Messenger;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.velocitypowered.api.command.BrigadierCommand;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds and registers every CleverMSG command. All commands check permissions at
 * execution time (not via Brigadier {@code requires()}) so players get a clear
 * "no permission" message instead of a "command not found" error.
 */
public final class VelocityCommands {

    private final Object plugin;
    private final ProxyServer server;
    private final CleverMsgEngine engine;
    private final CleverConfig config;
    private final CleverMSGVelocityPlugin mainPlugin;

    public VelocityCommands(Object plugin, ProxyServer server, CleverMsgEngine engine, CleverConfig config) {
        this.plugin = plugin;
        this.server = server;
        this.engine = engine;
        this.config = config;
        this.mainPlugin = plugin instanceof CleverMSGVelocityPlugin smp ? smp : null;
    }

    public void registerAll() {
        CommandManager commands = server.getCommandManager();

        // /msg <player> <message>  (aliases: /tell /w /whisper /m)
        LiteralArgumentBuilder<CommandSource> msg = LiteralArgumentBuilder.<CommandSource>literal("msg")
                .executes(ctx -> usage(ctx.getSource(), config.usageMsg()))
                .then(RequiredArgumentBuilder.<CommandSource, String>argument("target", StringArgumentType.word())
                        .suggests(onlinePlayerNames())
                        .executes(ctx -> usage(ctx.getSource(), config.usageMsg()))
                        .then(RequiredArgumentBuilder.<CommandSource, String>argument("message", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    CommandSource source = ctx.getSource();
                                    if (!require(source, "clevermsg.msg")) {
                                        return 0;
                                    }
                                    engine.sendMessage(messenger(source), StringArgumentType.getString(ctx, "target"),
                                            StringArgumentType.getString(ctx, "message"));
                                    return 1;
                                })));
        BrigadierCommand msgCommand = new BrigadierCommand(msg);
        commands.register(commands.metaBuilder(msgCommand).plugin(plugin)
                .aliases("tell", "w", "whisper", "m", "cmsg", "ctell").build(), msgCommand);

        // /r <message>  (aliases: /reply)
        LiteralArgumentBuilder<CommandSource> reply = LiteralArgumentBuilder.<CommandSource>literal("r")
                .executes(ctx -> usage(ctx.getSource(), config.usageReply()))
                .then(RequiredArgumentBuilder.<CommandSource, String>argument("message", StringArgumentType.greedyString())
                        .executes(ctx -> {
                            CommandSource source = ctx.getSource();
                            if (!require(source, "clevermsg.reply")) {
                                return 0;
                            }
                            engine.reply(messenger(source), StringArgumentType.getString(ctx, "message"));
                            return 1;
                        }));
        BrigadierCommand replyCommand = new BrigadierCommand(reply);
        commands.register(commands.metaBuilder(replyCommand).plugin(plugin)
                .aliases("reply").build(), replyCommand);

        // /msgtoggle  (aliases: /togglemsg /pmtoggle)
        LiteralArgumentBuilder<CommandSource> msgToggle = LiteralArgumentBuilder.<CommandSource>literal("msgtoggle")
                .executes(ctx -> {
                    CommandSource source = ctx.getSource();
                    if (!(source instanceof Player player)) {
                        source.sendMessage(Component.text("Only players can toggle their private messages."));
                        return 0;
                    }
                    if (!require(source, "clevermsg.msgtoggle")) {
                        return 0;
                    }
                    boolean nowBlocked = engine.toggle(player.getUniqueId());
                    sendConfigMessage(source, nowBlocked ? config.toggleOff() : config.toggleOn());
                    return 1;
                });
        BrigadierCommand msgToggleCommand = new BrigadierCommand(msgToggle);
        commands.register(commands.metaBuilder(msgToggleCommand).plugin(plugin)
                .aliases("togglemsg", "pmtoggle").build(), msgToggleCommand);

        // /socialspy
        LiteralArgumentBuilder<CommandSource> socialSpy = LiteralArgumentBuilder.<CommandSource>literal("socialspy")
                .executes(ctx -> {
                    CommandSource source = ctx.getSource();
                    if (!(source instanceof Player player)) {
                        source.sendMessage(Component.text("Only players can toggle social spy."));
                        return 0;
                    }
                    if (!require(source, "clevermsg.socialspy")) {
                        return 0;
                    }
                    boolean enabled = engine.toggleSocialSpy(player.getUniqueId());
                    sendConfigMessage(source, enabled ? config.socialSpyOn() : config.socialSpyOff());
                    return 1;
                });
        BrigadierCommand socialSpyCommand = new BrigadierCommand(socialSpy);
        commands.register(commands.metaBuilder(socialSpyCommand).plugin(plugin).build(), socialSpyCommand);

        // /msgignore [player|list]
        LiteralArgumentBuilder<CommandSource> msgIgnore = LiteralArgumentBuilder.<CommandSource>literal("msgignore")
                .executes(ctx -> {
                    CommandSource source = ctx.getSource();
                    if (!(source instanceof Player player)) {
                        source.sendMessage(Component.text("Only players can ignore other players."));
                        return 0;
                    }
                    if (!require(source, "clevermsg.ignore")) {
                        return 0;
                    }
                    showIgnoreList(source, player.getUniqueId());
                    return 1;
                })
                .then(RequiredArgumentBuilder.<CommandSource, String>argument("target", StringArgumentType.word())
                        .suggests(ignoreSuggestions())
                        .executes(ctx -> {
                            CommandSource source = ctx.getSource();
                            if (!(source instanceof Player player)) {
                                source.sendMessage(Component.text("Only players can ignore other players."));
                                return 0;
                            }
                            if (!require(source, "clevermsg.ignore")) {
                                return 0;
                            }
                            String arg = StringArgumentType.getString(ctx, "target");
                            if (arg.equalsIgnoreCase("list")) {
                                showIgnoreList(source, player.getUniqueId());
                                return 1;
                            }
                            Messenger target = findOnlinePlayer(arg);
                            if (target == null) {
                                engine.sendFormatted(messenger(source), config.playerNotFound(), Map.of("target", arg));
                                return 1;
                            }
                            if (target.uuid() != null && target.uuid().equals(player.getUniqueId())) {
                                sendConfigMessage(source, config.ignoreSelf());
                                return 1;
                            }
                            boolean nowIgnored = engine.toggleIgnore(player.getUniqueId(), target.uuid(), target.name());
                            engine.sendFormatted(messenger(source),
                                    nowIgnored ? config.ignoreAdded() : config.ignoreRemoved(),
                                    Map.of("target", target.name()));
                            return 1;
                        }));
        BrigadierCommand msgIgnoreCommand = new BrigadierCommand(msgIgnore);
        commands.register(commands.metaBuilder(msgIgnoreCommand).plugin(plugin)
                .aliases("ignoremsg").build(), msgIgnoreCommand);

        // /clevermsg reload — admin
        LiteralArgumentBuilder<CommandSource> admin = LiteralArgumentBuilder.<CommandSource>literal("clevermsg")
                .executes(ctx -> {
                    ctx.getSource().sendMessage(Component.text("CleverMSG v3.1 by Master_Grazer - subcommands: /clevermsg reload"));
                    return 1;
                })
                .then(LiteralArgumentBuilder.<CommandSource>literal("reload")
                        .executes(ctx -> {
                            CommandSource source = ctx.getSource();
                            if (!require(source, "clevermsg.admin")) {
                                return 0;
                            }
                            if (mainPlugin == null) {
                                return 0;
                            }
                            boolean ok = mainPlugin.reloadConfiguration();
                            sendConfigMessage(source, ok ? config.reloadSuccess() : config.reloadFailure());
                            return ok ? 1 : 0;
                        }));
        BrigadierCommand adminCommand = new BrigadierCommand(admin);
        commands.register(commands.metaBuilder(adminCommand).plugin(plugin).build(), adminCommand);
    }

    private Messenger messenger(CommandSource source) {
        if (source instanceof Player player) {
            return VelocityMessenger.ofPlayer(player);
        }
        return VelocityMessenger.ofConsole(server.getConsoleCommandSource());
    }

    private boolean require(CommandSource source, String permission) {
        if (source.hasPermission(permission)) {
            return true;
        }
        sendConfigMessage(source, config.noPermission());
        return false;
    }

    private int usage(CommandSource source, String usage) {
        sendConfigMessage(source, usage);
        return 1;
    }

    private void sendConfigMessage(CommandSource source, String format) {
        engine.sendFormatted(messenger(source), format, Map.of());
    }

    @Nullable
    private Messenger findOnlinePlayer(String name) {
        return server.getPlayer(name).map(VelocityMessenger::ofPlayer).orElse(null);
    }

    private void showIgnoreList(CommandSource source, java.util.UUID owner) {
        List<String> names = engine.ignoreList(owner);
        if (names.isEmpty()) {
            sendConfigMessage(source, config.ignoreListEmpty());
            return;
        }
        engine.sendFormatted(messenger(source), config.ignoreList(),
                Map.of("targets", String.join(", ", names)));
    }

    private SuggestionProvider<CommandSource> ignoreSuggestions() {
        return (context, builder) -> {
            String remaining = builder.getRemainingLowerCase();
            if ("list".startsWith(remaining)) {
                builder.suggest("list");
            }
            server.getAllPlayers().stream()
                    .map(Player::getUsername)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(remaining))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .forEach(builder::suggest);
            return builder.buildFuture();
        };
    }

    private SuggestionProvider<CommandSource> onlinePlayerNames() {
        return (context, builder) -> {
            String remaining = builder.getRemainingLowerCase();
            server.getAllPlayers().stream()
                    .map(Player::getUsername)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(remaining))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .forEach(builder::suggest);
            return builder.buildFuture();
        };
    }
}
