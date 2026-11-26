package com.clevermsg.core;

import java.util.Collection;
import java.util.UUID;
import org.jetbrains.annotations.Nullable;

/**
 * Everything the messaging engine needs from the hosting platform
 * (Velocity proxy or Paper/Purpur server).
 */
public interface Platform {

    /** Finds an online player by (case-insensitive) name. */
    @Nullable
    Messenger findPlayer(String name);

    /** Finds an online player by UUID. */
    @Nullable
    Messenger findPlayer(UUID uuid);

    /** All currently online players. */
    Collection<Messenger> onlinePlayers();

    /** The console as a message target. */
    Messenger console();
}
