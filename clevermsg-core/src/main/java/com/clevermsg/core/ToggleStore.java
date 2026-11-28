package com.clevermsg.core;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.Collection;

/**
 * Persists which players toggled private messages off. Stored as a small JSON
 * array of UUID strings. Writes are synchronous but tiny (one small file per
 * toggle); both platforms tolerate this on their command threads.
 */
public final class ToggleStore {

    private final Path file;
    private final CoreLogger logger;
    private final Gson gson = new Gson();

    public ToggleStore(Path file, CoreLogger logger) {
        this.file = file;
        this.logger = logger;
    }

    public void loadInto(Set<UUID> toggledOff) {
        if (!Files.exists(file)) {
            return;
        }
        try {
            if (Files.size(file) > 1_000_000L) {
                logger.warn("Toggle file " + file.getFileName() + " exceeds 1 MB (corrupt or planted?); starting with an empty list.");
                return;
            }
            String json = Files.readString(file);
            JsonArray array = JsonParser.parseString(json).getAsJsonArray();
            for (JsonElement element : array) {
                try {
                    toggledOff.add(UUID.fromString(element.getAsString()));
                } catch (IllegalArgumentException ignored) {
                    // skip malformed entries rather than failing startup
                }
            }
        } catch (Exception e) {
            logger.warn("Could not read " + file.getFileName() + " (" + e.getMessage()
                    + "); starting with an empty toggle list.");
        }
    }

    public void save(Collection<UUID> toggledOff) {
        try {
            List<String> sorted = new ArrayList<>();
            toggledOff.stream().map(UUID::toString).sorted().forEach(sorted::add);
            JsonArray array = new JsonArray();
            sorted.forEach(array::add);
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, array.toString());
        } catch (IOException e) {
            logger.warn("Could not write " + file.getFileName() + ": " + e.getMessage());
        }
    }
}
