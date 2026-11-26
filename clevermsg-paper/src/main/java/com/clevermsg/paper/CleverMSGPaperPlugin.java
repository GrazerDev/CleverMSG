package com.clevermsg.paper;

import com.clevermsg.core.CleverConfig;
import com.clevermsg.core.CleverMsgEngine;
import com.clevermsg.core.CoreLogger;
import com.clevermsg.core.LuckPermsHook;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

/**
 * CleverMSG - secure private messaging for Paper/Purpur (verified on Purpur 1.21.11).
 * <p>Player-typed text is never parsed as MiniMessage; only admin-controlled
 * config formats are. Developed by Master_Grazer.</p>
 */
public final class CleverMSGPaperPlugin extends JavaPlugin {

    private CleverConfig config;
    private CleverMsgEngine engine;

    @Override
    public void onEnable() {
        CoreLogger logger = new JulCoreLogger(getLogger());
        try {
            Files.createDirectories(getDataFolder().toPath());
            config = new CleverConfig(getDataFolder().toPath().resolve("config.yml"), logger);
            config.load();
        } catch (Exception e) {
            getLogger().severe("CleverMSG failed to load its configuration; the plugin will not enable.");
            getLogger().severe(e.toString());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        boolean luckPermsPresent = getServer().getPluginManager().getPlugin("LuckPerms") != null;
        LuckPermsHook luckPerms = LuckPermsHook.createIfPresent(luckPermsPresent, logger);

        PaperPlatform platform = new PaperPlatform();
        engine = new CleverMsgEngine(platform, logger, config, luckPerms,
                getDataFolder().toPath().resolve("toggles.json"),
                getDataFolder().toPath().resolve("ignores.json"));
        engine.loadToggles();
        engine.loadIgnores();

        PaperCommand executor = new PaperCommand(this, engine, config);
        for (String name : List.of("msg", "cmsg", "r", "msgtoggle", "socialspy", "msgignore", "clevermsg")) {
            PluginCommand command = getCommand(name);
            if (command != null) {
                command.setExecutor(executor);
                command.setTabCompleter(executor);
            } else {
                getLogger().warning("Command /" + name + " is missing from plugin.yml - it will not work.");
            }
        }

        getServer().getPluginManager().registerEvents(new PaperListener(engine), this);

        getLogger().info("CleverMSG v3.1 by Master_Grazer enabled. Player messages are never parsed as MiniMessage.");
    }

    @Override
    public void onDisable() {
        if (engine != null) {
            engine.saveToggles();
        }
    }

    /** Re-reads config.yml from disk. Keeps the previous config on failure. */
    public boolean reloadConfiguration() {
        try {
            config.load();
            return true;
        } catch (Exception e) {
            getLogger().severe("CleverMSG failed to reload config.yml; keeping previous configuration: " + e);
            return false;
        }
    }
}
