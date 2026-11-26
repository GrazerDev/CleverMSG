package com.clevermsg.paper;

import com.clevermsg.core.CleverMsgEngine;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/** Cleans up transient per-session state when a player leaves. */
public final class PaperListener implements Listener {

    private final CleverMsgEngine engine;

    public PaperListener(CleverMsgEngine engine) {
        this.engine = engine;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        engine.handleDisconnect(event.getPlayer().getUniqueId());
    }
}
