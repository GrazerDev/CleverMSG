package com.clevermsg.core;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.lang.reflect.Type;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Persists personal ignore lists: owner UUID -&gt; { ignored UUID -&gt; last known name }.
 * The last known name is stored so {@code /msgignore list} can show readable
 * names even after the ignored player logged off. Writes are synchronous but
 * tiny (one small file per toggle) and only ever happen on command threads.
 */
public final class IgnoreStore {

    private static final Type DISK_TYPE = new TypeToken<Map<String, Map<String, String>>>() {}.getType();

    private final Path file;
    private final CoreLogger logger;
    private final Gson gson = new Gson();

    public IgnoreStore(Path file, CoreLogger logger) {
        this.file = file;
        this.logger = logger;
    }

    /** Loads the file into {@code target}; malformed entries are skipped, never fatal. */
    public void loadInto(Map<UUID, Map<UUID, String>> target) {
        if (!Files.exists(file)) {
            return;
        }
        try {
            if (Files.size(file) > 1_000_000L) {
                logger.warn("Ignore file " + file.getFileName() + " exceeds 1 MB (corrupt or planted?); starting with empty ignore lists.");
                return;
            }
            String json = Files.readString(file);
            Map<String, Map<String, String>> raw = gson.fromJson(json, DISK_TYPE);
            if (raw == null) {
                return;
            }
            for (Map.Entry<String, Map<String, String>> ownerEntry : raw.entrySet()) {
                final UUID owner;
                try {
                    owner = UUID.fromString(ownerEntry.getKey());
                } catch (IllegalArgumentException e) {
                    continue;
                }
                Map<UUID, String> inner = target.computeIfAbsent(owner, k -> new ConcurrentHashMap<>());
                if (ownerEntry.getValue() == null) {
                    continue;
                }
                for (Map.Entry<String, String> ignoredEntry : ownerEntry.getValue().entrySet()) {
                    try {
                        String name = ignoredEntry.getValue();
                        inner.put(UUID.fromString(ignoredEntry.getKey()),
                                name == null || name.isBlank() ? "Unknown" : name);
                    } catch (IllegalArgumentException ignored) {
                        // skip malformed entries rather than failing startup
                    }
                }
            }
        } catch (Exception e) {
            logger.warn("Could not read " + file.getFileName() + " (" + e.getMessage()
                    + "); starting with empty ignore lists.");
        }
    }

    /** Synchronous snapshot save. */
    public void save(Map<UUID, Map<UUID, String>> ignores) {
        try {
            Map<String, Map<String, String>> raw = new TreeMap<>();
            for (Map.Entry<UUID, Map<UUID, String>> ownerEntry : ignores.entrySet()) {
                Map<String, String> inner = new TreeMap<>();
                for (Map.Entry<UUID, String> ignoredEntry : ownerEntry.getValue().entrySet()) {
                    inner.put(ignoredEntry.getKey().toString(), ignoredEntry.getValue());
                }
                raw.put(ownerEntry.getKey().toString(), inner);
            }
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, gson.toJson(raw));
        } catch (IOException e) {
            logger.warn("Could not write " + file.getFileName() + ": " + e.getMessage());
        }
    }
}
