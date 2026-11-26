package com.clevermsg.paper;

import com.clevermsg.core.Messenger;
import com.clevermsg.core.Platform;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.UUID;
import java.util.stream.Collectors;

/** Paper/Purpur implementation of the core {@link Platform} abstraction. */
public final class PaperPlatform implements Platform {

    @Override
    public Messenger findPlayer(String name) {
        Player player = Bukkit.getPlayerExact(name);
        if (player == null) {
            // fall back to case-insensitive scan across online players
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.getName().equalsIgnoreCase(name)) {
                    player = online;
                    break;
                }
            }
        }
        return player == null ? null : PaperMessenger.of(player);
    }

    @Override
    public Messenger findPlayer(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        return player == null ? null : PaperMessenger.of(player);
    }

    @Override
    public Collection<Messenger> onlinePlayers() {
        return Bukkit.getOnlinePlayers().stream()
                .map(PaperMessenger::of)
                .collect(Collectors.toList());
    }

    @Override
    public Messenger console() {
        return PaperMessenger.of(Bukkit.getConsoleSender());
    }
}
