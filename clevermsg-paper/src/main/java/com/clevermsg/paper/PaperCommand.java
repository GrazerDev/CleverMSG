package com.clevermsg.paper;

import com.clevermsg.core.CleverConfig;
import com.clevermsg.core.CleverMsgEngine;
import com.clevermsg.core.Messenger;
import net.kyori.adventure.text.Component;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Bukkit command executor + tab completer for all CleverMSG commands. */
public final class PaperCommand implements CommandExecutor, TabCompleter {

    private final CleverMSGPaperPlugin plugin;
    private final CleverMsgEngine engine;
    private final CleverConfig config;

    public PaperCommand(CleverMSGPaperPlugin plugin, CleverMsgEngine engine, CleverConfig config) {
        this.plugin = plugin;
        this.engine = engine;
        this.config = config;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        Messenger messenger = PaperMessenger.of(sender);
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "msg", "cmsg" -> {
                if (!require(messenger, "clevermsg.msg")) {
                    return true;
                }
                if (args.length < 2) {
                    engine.sendFormatted(messenger, config.usageMsg(), Map.of());
                    return true;
                }
                String target = args[0];
                String message = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                engine.sendMessage(messenger, target, message);
                return true;
            }
            case "r" -> {
                if (!require(messenger, "clevermsg.reply")) {
                    return true;
                }
                if (args.length == 0) {
                    engine.sendFormatted(messenger, config.usageReply(), Map.of());
                    return true;
                }
                engine.reply(messenger, String.join(" ", args));
                return true;
            }
            case "msgtoggle" -> {
                if (!(sender instanceof Player player)) {
                    messenger.sendMessage(Component.text("Only players can toggle their private messages."));
                    return true;
                }
                if (!require(messenger, "clevermsg.msgtoggle")) {
                    return true;
                }
                boolean nowBlocked = engine.toggle(player.getUniqueId());
                engine.sendFormatted(messenger, nowBlocked ? config.toggleOff() : config.toggleOn(), Map.of());
                return true;
            }
            case "socialspy" -> {
                if (!(sender instanceof Player player)) {
                    messenger.sendMessage(Component.text("Only players can toggle social spy."));
                    return true;
                }
                if (!require(messenger, "clevermsg.socialspy")) {
                    return true;
                }
                boolean enabled = engine.toggleSocialSpy(player.getUniqueId());
                engine.sendFormatted(messenger, enabled ? config.socialSpyOn() : config.socialSpyOff(), Map.of());
                return true;
            }
            case "msgignore" -> {
                if (!(sender instanceof Player player)) {
                    messenger.sendMessage(Component.text("Only players can ignore other players."));
                    return true;
                }
                if (!require(messenger, "clevermsg.ignore")) {
                    return true;
                }
                if (args.length == 0 || args[0].equalsIgnoreCase("list")) {
                    List<String> names = engine.ignoreList(player.getUniqueId());
                    if (names.isEmpty()) {
                        engine.sendFormatted(messenger, config.ignoreListEmpty(), Map.of());
                    } else {
                        engine.sendFormatted(messenger, config.ignoreList(),
                                Map.of("targets", String.join(", ", names)));
                    }
                    return true;
                }
                String targetName = args[0];
                Player target = findOnline(targetName);
                if (target == null) {
                    engine.sendFormatted(messenger, config.playerNotFound(), Map.of("target", targetName));
                    return true;
                }
                if (target.getUniqueId().equals(player.getUniqueId())) {
                    engine.sendFormatted(messenger, config.ignoreSelf(), Map.of());
                    return true;
                }
                boolean nowIgnored = engine.toggleIgnore(player.getUniqueId(), target.getUniqueId(), target.getName());
                engine.sendFormatted(messenger, nowIgnored ? config.ignoreAdded() : config.ignoreRemoved(),
                        Map.of("target", target.getName()));
                return true;
            }
            case "clevermsg" -> {
                if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
                    if (!require(messenger, "clevermsg.admin")) {
                        return true;
                    }
                    boolean ok = plugin.reloadConfiguration();
                    engine.sendFormatted(messenger, ok ? config.reloadSuccess() : config.reloadFailure(), Map.of());
                    return true;
                }
                messenger.sendMessage(Component.text("CleverMSG v3.1 by Master_Grazer - subcommands: /clevermsg reload"));
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String label, @NotNull String[] args) {
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "msg", "cmsg" -> {
                if (args.length == 1) {
                    return filterPlayers(args[0]);
                }
                if (args.length > 2 || (args.length == 2 && !args[1].isEmpty())) {
                    // 2nd argument is the free-text message: nothing useful to suggest
                    return List.of();
                }
                return List.of();
            }
            case "msgignore" -> {
                if (args.length == 1) {
                    List<String> options = new ArrayList<>();
                    options.add("list");
                    options.addAll(filterPlayers(args[0]));
                    return filterPrefixed(options, args[0]);
                }
                return List.of();
            }
            case "clevermsg" -> {
                if (args.length == 1) {
                    return filterPrefixed(List.of("reload"), args[0]);
                }
                return List.of();
            }
            default -> {
                return List.of();
            }
        }
    }

    private List<String> filterPlayers(String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> names = new ArrayList<>();
        for (Player player : org.bukkit.Bukkit.getOnlinePlayers()) {
            if (player.getName().toLowerCase(Locale.ROOT).startsWith(lower)) {
                names.add(player.getName());
            }
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    private List<String> filterPrefixed(List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        return options.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(lower)).toList();
    }

    private @Nullable Player findOnline(String name) {
        Player target = org.bukkit.Bukkit.getPlayerExact(name);
        if (target != null) {
            return target;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        for (Player online : org.bukkit.Bukkit.getOnlinePlayers()) {
            if (online.getName().toLowerCase(Locale.ROOT).equals(lower)) {
                return online;
            }
        }
        return null;
    }

    private boolean require(Messenger messenger, String permission) {
        if (messenger.hasPermission(permission)) {
            return true;
        }
        engine.sendFormatted(messenger, config.noPermission(), Map.of());
        return false;
    }

}
