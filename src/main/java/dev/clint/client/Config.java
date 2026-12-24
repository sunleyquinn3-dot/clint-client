package dev.clint.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Profiles: module switches, settings, keybinds and block selections. */
final class Config {
    static final Logger LOG = LoggerFactory.getLogger("clintclient");
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int VERSION = 3;

    static final class BlockPick {
        String id;
        boolean on = true;
        int color = 0xFFFFFFFF;
        /** Optional block-state filter such as "age=7,berries=true". */
        String state = "";

        private BlockPick() {
        }

        BlockPick(String id, int color) {
            this.id = id;
            this.color = color;
        }
    }

    /** Selections for Block ESP. */
    static final List<BlockPick> picks = new ArrayList<>();
    /** Per-block switches and colours for the stash, amethyst and plant finders. */
    static final Map<String, BlockPick> finder = new LinkedHashMap<>();
    static final List<String> excluded = new ArrayList<>();
    static String profile = "default";
    private static boolean dirty;

    static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("clintclient");
    }

    private static Path file(String name) {
        return dir().resolve("profiles").resolve(name + ".json");
    }

    static void markDirty() {
        dirty = true;
    }

    static void saveIfDirty() {
        if (dirty) {
            save();
        }
    }

    static String clean(String name) {
        String out = name.replaceAll("[^a-zA-Z0-9_-]", "_");
        return out.isBlank() ? "default" : out.substring(0, Math.min(40, out.length()));
    }

    static List<String> profiles() {
        try (Stream<Path> files = Files.list(dir().resolve("profiles"))) {
            return files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - 5)).sorted().toList();
        } catch (IOException e) {
            return List.of(profile);
        }
    }

    static void loadActive() {
        try {
            Path active = dir().resolve("active.txt");
            if (Files.exists(active)) {
                profile = clean(Files.readString(active).trim());
            }
        } catch (IOException e) {
            LOG.warn("Could not read the active profile name", e);
        }
        load(profile);
    }

    static void defaults() {
        Freecam.set(false);
        for (Module module : Modules.ALL) {
            module.reset();
            module.enabled = module == Modules.WAYPOINTS;
        }
        picks.clear();
        picks.add(new BlockPick("minecraft:chest", 0xFFFFA726));
        picks.add(new BlockPick("minecraft:trapped_chest", 0xFFFF7043));
        picks.add(new BlockPick("minecraft:ender_chest", 0xFF26C6DA));
        picks.add(new BlockPick("minecraft:barrel", 0xFFBCAAA4));
        picks.add(new BlockPick("minecraft:spawner", 0xFF78909C));
        finder.clear();
        excluded.clear();
        markDirty();
    }

    static void load(String name) {
        profile = clean(name);
        defaults();
        Path main = file(profile);
        Path backup = main.resolveSibling(profile + ".json.bak");
        for (Path path : List.of(main, backup)) {
            if (!Files.exists(path)) {
                continue;
            }
            try {
                read(JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject());
                LOG.info("Loaded profile {} from {}", profile, path.getFileName());
                break;
            } catch (Exception e) {
                LOG.error("Could not load {}, trying the next option", path, e);
                defaults();
                try {
                    Files.copy(path, path.resolveSibling(path.getFileName() + ".broken"),
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException copy) {
                    LOG.warn("Could not keep a copy of the broken file", copy);
                }
            }
        }
        try {
            write(dir().resolve("active.txt"), profile);
        } catch (IOException e) {
            LOG.warn("Could not save the active profile name", e);
        }
        markDirty();
    }

    private static void read(JsonObject root) {
        // Version migration point: older files simply miss newer keys and keep their defaults.
        JsonObject modules = root.getAsJsonObject("modules");
        if (modules != null) {
            for (Module module : Modules.ALL) {
                JsonObject m = modules.getAsJsonObject(module.id);
                if (m == null) {
                    continue;
                }
                if (module.toggleable && module != Modules.FREECAM && module != Modules.BUILDER && module != Modules.DIGGER && m.has("enabled")) {
                    module.enabled = m.get("enabled").getAsBoolean();
                }
                if (m.has("key")) {
                    module.key = m.get("key").getAsInt();
                }
                for (Setting setting : module.settings) {
                    setting.fromJson(m.get(setting.id));
                }
            }
        }
        if (root.has("picks")) {
            picks.clear();
            for (BlockPick pick : GSON.fromJson(root.get("picks"), BlockPick[].class)) {
                if (valid(pick)) {
                    picks.add(pick);
                }
            }
        }
        if (root.has("finder")) {
            for (BlockPick pick : GSON.fromJson(root.get("finder"), BlockPick[].class)) {
                if (valid(pick)) {
                    finder.put(pick.id, pick);
                }
            }
        }
        if (root.has("excluded")) {
            for (String id : GSON.fromJson(root.get("excluded"), String[].class)) {
                if (id != null) {
                    excluded.add(id);
                }
            }
        }
    }

    private static boolean valid(BlockPick pick) {
        if (pick == null || pick.id == null) {
            return false;
        }
        pick.color |= 0xFF000000;
        if (pick.state == null) {
            pick.state = "";
        }
        return true;
    }

    static void save() {
        JsonObject root = new JsonObject();
        root.addProperty("version", VERSION);
        JsonObject modules = new JsonObject();
        for (Module module : Modules.ALL) {
            JsonObject m = new JsonObject();
            m.addProperty("enabled", module.enabled);
            m.addProperty("key", module.key);
            module.settings.forEach(s -> m.add(s.id, s.toJson()));
            modules.add(module.id, m);
        }
        root.add("modules", modules);
        root.add("picks", GSON.toJsonTree(picks));
        root.add("finder", GSON.toJsonTree(finder.values()));
        root.add("excluded", GSON.toJsonTree(excluded));
        try {
            Path main = file(profile);
            if (Files.exists(main)) {
                Files.copy(main, main.resolveSibling(profile + ".json.bak"), StandardCopyOption.REPLACE_EXISTING);
            }
            write(main, GSON.toJson(root));
            dirty = false;
        } catch (IOException e) {
            LOG.error("Could not save profile {}", profile, e);
        }
    }

    /** Writes to a temporary file first so a crash cannot leave half a file behind. */
    static void write(Path path, String text) throws IOException {
        Files.createDirectories(path.getParent());
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(temp, text, StandardCharsets.UTF_8);
        Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
    }
}
