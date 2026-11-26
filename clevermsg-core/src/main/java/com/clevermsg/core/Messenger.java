package com.clevermsg.core;

import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Platform-agnostic handle for anyone who can send/receive messages:
 * a player, or the console.
 */
public interface Messenger {

    /** Display name: the username, or "Console" for the console. */
    String name();

    /** Player UUID, or {@code null} for the console. */
    @Nullable
    UUID uuid();

    boolean isConsole();

    boolean hasPermission(String permission);

    /** Sends an Adventure component. Platforms implement this with their native audience. */
    void sendMessage(Component component);
}
