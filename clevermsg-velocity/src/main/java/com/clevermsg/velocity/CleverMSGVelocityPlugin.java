package com.clevermsg.velocity;

import com.google.inject.Inject;
import com.clevermsg.core.CleverConfig;
import com.clevermsg.core.CleverMsgEngine;
import com.clevermsg.core.CoreLogger;
import com.clevermsg.core.LuckPermsHook;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * CleverMSG - secure private messaging for Velocity.
 * <p>Player-typed text is never parsed as MiniMessage; only admin-controlled
 * config formats are. Developed by Master_Grazer.</p>
 */
public final class CleverMSGVelocityPlugin {

    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDirectory;

    private CleverConfig config;
    private CleverMsgEngine engine;

    @Inject
    public CleverMSGVelocityPlugin(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory) {
        this.server = server;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
    }

    @Subscribe
    public void onProxyInitialization(ProxyInitializeEvent event) {
        CoreLogger coreLogger = new Slf4jCoreLogger(logger);
        try {
            Files.createDirectories(dataDirectory);
            this.config = new CleverConfig(dataDirectory.resolve("config.yml"), coreLogger);
            this.config.load();
        } catch (Exception e) {
            logger.error("CleverMSG failed to load its configuration; the plugin will not enable.", e);
            return;
        }

        LuckPermsHook luckPerms = LuckPermsHook.createIfPresent(
                server.getPluginManager().isLoaded("luckperms"), coreLogger);
        VelocityPlatform platform = new VelocityPlatform(server);
        this.engine = new CleverMsgEngine(platform, coreLogger, config, luckPerms,
                dataDirectory.resolve("toggles.json"), dataDirectory.resolve("ignores.json"));
        this.engine.loadToggles();
        this.engine.loadIgnores();

        new VelocityCommands(this, server, engine, config).registerAll();

        logger.info("CleverMSG v3.1 by Master_Grazer enabled. Player messages are never parsed as MiniMessage.");
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        if (engine != null) {
            engine.saveToggles();
        }
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        if (engine != null) {
            engine.handleDisconnect(event.getPlayer().getUniqueId());
        }
    }

    /** Re-reads config.yml from disk. Keeps the previous config on failure. */
    public boolean reloadConfiguration() {
        try {
            config.load();
            return true;
        } catch (Exception e) {
            logger.error("CleverMSG failed to reload config.yml; keeping previous configuration.", e);
            return false;
        }
    }
}
