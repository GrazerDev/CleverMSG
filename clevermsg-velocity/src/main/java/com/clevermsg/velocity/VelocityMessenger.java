package com.clevermsg.velocity;

import com.clevermsg.core.Messenger;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.proxy.ConsoleCommandSource;
import com.velocitypowered.api.proxy.Player;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Wraps a Velocity command source (player or console) as a core {@link Messenger}. */
final class VelocityMessenger implements Messenger {

    private final CommandSource source;
    private final String name;
    @Nullable
    private final UUID uuid;

    private VelocityMessenger(CommandSource source, String name, @Nullable UUID uuid) {
        this.source = source;
        this.name = name;
        this.uuid = uuid;
    }

    static VelocityMessenger ofPlayer(Player player) {
        return new VelocityMessenger(player, player.getUsername(), player.getUniqueId());
    }

    static VelocityMessenger ofConsole(ConsoleCommandSource console) {
        return new VelocityMessenger(console, "Console", null);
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
        return source.hasPermission(permission);
    }

    @Override
    public void sendMessage(Component component) {
        source.sendMessage(component);
    }
}
