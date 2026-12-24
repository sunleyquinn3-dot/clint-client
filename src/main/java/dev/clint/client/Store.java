package dev.clint.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Saved data for one world or server: discoveries, waypoints, marked chunks and friends. */
final class Store {
    static final class Discovery {
        String id = UUID.randomUUID().toString().substring(0, 8);
        String name = "";
        String category = "";
        String dimension = "";
        int x, y, z;
        int score;
        List<String> reasons = new ArrayList<>();
        List<String> blocks = new ArrayList<>();
        long first, last;
        String notes = "";
        boolean investigated, falsePositive, confirmed;

        Confidence confidence() {
            return Confidence.of(score, Modules.BASE.get("possible").integer(),
                    Modules.BASE.get("likely").integer(), confirmed);
        }
    }

    static final class Waypoint {
        String name = "Waypoint";
        String category = "General";
        String dimension = "minecraft:overworld";
        int x, y, z;
        int color = 0xFF42A5F5;
        boolean on = true;
    }

    static final class Data {
        List<Discovery> discoveries = new ArrayList<>();
        List<Waypoint> waypoints = new ArrayList<>();
        List<String> markedChunks = new ArrayList<>();
        List<String> friends = new ArrayList<>();
    }

    static Data data = new Data();
    private static String world;
    private static boolean dirty;

    static void markDirty() {
        dirty = true;
    }

    static boolean isOpen() {
        return world != null;
    }

    private static Path file(String key) {
        return Config.dir().resolve("worlds").resolve(key + ".json");
    }

    static void open(String key) {
        if (key.equals(world)) {
            return;
        }
        close();
        world = key;
        data = read(file(key));
    }

    static void close() {
        saveIfDirty();
        world = null;
        data = new Data();
    }

    private static Data read(Path path) {
        if (!Files.exists(path)) {
            return new Data();
        }
        try {
            Data loaded = Config.GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), Data.class);
            return sanitize(loaded);
        } catch (Exception e) {
            Config.LOG.error("Could not load {}; keeping a copy and starting empty", path, e);
            try {
                Files.copy(path, path.resolveSibling(path.getFileName() + ".broken-" + System.currentTimeMillis()));
            } catch (IOException copy) {
                Config.LOG.warn("Could not keep a copy", copy);
            }
            return new Data();
        }
    }

    private static Data sanitize(Data in) {
        Data out = new Data();
        if (in == null) {
            return out;
        }
        if (in.discoveries != null) {
            in.discoveries.stream().filter(d -> d != null && d.id != null && d.category != null
                    && d.dimension != null).forEach(d -> {
                d.name = d.name == null ? d.category : d.name;
                d.notes = d.notes == null ? "" : d.notes;
                d.reasons = d.reasons == null ? new ArrayList<>() : d.reasons;
                d.blocks = d.blocks == null ? new ArrayList<>() : d.blocks;
                out.discoveries.add(d);
            });
        }
        if (in.waypoints != null) {
            in.waypoints.stream().filter(w -> w != null && w.name != null && w.dimension != null).forEach(w -> {
                w.category = w.category == null ? "General" : w.category;
                out.waypoints.add(w);
            });
        }
        if (in.markedChunks != null) {
            out.markedChunks.addAll(in.markedChunks);
        }
        if (in.friends != null) {
            out.friends.addAll(in.friends);
        }
        return out;
    }

    static void saveIfDirty() {
        if (!dirty || world == null) {
            return;
        }
        try {
            Config.write(file(world), Config.GSON.toJson(data));
            dirty = false;
        } catch (IOException e) {
            Config.LOG.error("Could not save world data", e);
        }
    }

    static String export() {
        String name = "export-" + System.currentTimeMillis() + ".json";
        try {
            Config.write(Config.dir().resolve("export").resolve(name), Config.GSON.toJson(data));
            return "Saved to config/clintclient/export/" + name;
        } catch (IOException e) {
            Config.LOG.error("Export failed", e);
            return "Export failed, see the log";
        }
    }

    /** Merges config/clintclient/import.json, skipping records that already exist. */
    static String importFile() {
        Path path = Config.dir().resolve("import.json");
        if (world == null || !Files.exists(path)) {
            return "Put a file at config/clintclient/import.json first";
        }
        Data in = read(path);
        int added = 0;
        for (Discovery d : in.discoveries) {
            if (data.discoveries.stream().noneMatch(o -> o.id.equals(d.id))) {
                data.discoveries.add(d);
                added++;
            }
        }
        for (Waypoint w : in.waypoints) {
            if (data.waypoints.stream().noneMatch(o -> o.x == w.x && o.y == w.y && o.z == w.z
                    && o.dimension.equals(w.dimension))) {
                data.waypoints.add(w);
                added++;
            }
        }
        markDirty();
        return "Imported " + added + " records";
    }
}
