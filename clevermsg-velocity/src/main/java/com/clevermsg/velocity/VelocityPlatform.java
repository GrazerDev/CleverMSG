package com.clevermsg.velocity;

import com.clevermsg.core.Messenger;
import com.clevermsg.core.Platform;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;

import java.util.Collection;
import java.util.UUID;
import java.util.stream.Collectors;

/** Velocity implementation of the core {@link Platform} abstraction. */
public final class VelocityPlatform implements Platform {

    private final ProxyServer server;

    public VelocityPlatform(ProxyServer server) {
        this.server = server;
    }

    @Override
    public Messenger findPlayer(String name) {
        // Velocity resolves usernames case-insensitively via its internal name map (O(1))
        return server.getPlayer(name).map(VelocityMessenger::ofPlayer).orElse(null);
    }

    @Override
    public Messenger findPlayer(UUID uuid) {
        return server.getPlayer(uuid)
                .map(VelocityMessenger::ofPlayer)
                .orElse(null);
    }

    @Override
    public Collection<Messenger> onlinePlayers() {
        return server.getAllPlayers().stream()
                .map(VelocityMessenger::ofPlayer)
                .collect(Collectors.toList());
    }

    @Override
    public Messenger console() {
        return VelocityMessenger.ofConsole(server.getConsoleCommandSource());
    }
}
