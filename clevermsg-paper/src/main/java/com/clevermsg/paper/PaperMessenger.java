package com.clevermsg.paper;

import com.clevermsg.core.Messenger;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Wraps a Bukkit command sender (player or console) as a core {@link Messenger}. */
final class PaperMessenger implements Messenger {

    private final CommandSender sender;
    private final String name;
    @Nullable
    private final UUID uuid;

    private PaperMessenger(CommandSender sender, String name, @Nullable UUID uuid) {
        this.sender = sender;
        this.name = name;
        this.uuid = uuid;
    }

    static PaperMessenger of(CommandSender sender) {
        if (sender instanceof Player player) {
            return new PaperMessenger(sender, player.getName(), player.getUniqueId());
        }
        return new PaperMessenger(sender, "Console", null);
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public @Nullable UUID uuid() {
        return uuid;
    }

    @Override
    public boolean isConsole() {
        return uuid == null;
    }

    @Override
    public boolean hasPermission(String permission) {
        return sender.hasPermission(permission);
    }

    @Override
    public void sendMessage(Component component) {
        sender.sendMessage(component);
    }
}
