package dev.clint.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/** Which blocks each highlighting module cares about, and block helpers. */
final class BlockEsp {
    /** Quick-add groups for the Block ESP page. */
    static final Map<String, String[]> CATEGORIES = new java.util.LinkedHashMap<>();
    static final List<Config.BlockPick> STASH = new ArrayList<>();
    static final List<Config.BlockPick> AMETHYST = new ArrayList<>();
    static final List<Config.BlockPick> PLANTS = new ArrayList<>();

    private static final String[] COLORS = {"white", "orange", "magenta", "light_blue", "yellow", "lime",
            "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};

    static {
        CATEGORIES.put("Ores", new String[] {"diamond_ore", "deepslate_diamond_ore", "ancient_debris",
                "emerald_ore", "deepslate_emerald_ore", "gold_ore", "deepslate_gold_ore", "iron_ore",
                "deepslate_iron_ore"});
        CATEGORIES.put("Redstone", new String[] {"hopper", "observer", "piston", "sticky_piston",
                "repeater", "comparator", "dropper", "dispenser"});
        CATEGORIES.put("Workstations", new String[] {"crafting_table", "furnace", "blast_furnace", "smoker",
                "enchanting_table", "anvil", "brewing_stand"});
        CATEGORIES.put("Portals", new String[] {"nether_portal", "end_portal", "end_portal_frame"});

        for (String id : new String[] {"chest", "trapped_chest", "ender_chest", "barrel", "shulker_box",
                "hopper", "dispenser", "dropper", "furnace", "blast_furnace", "smoker", "crafter"}) {
            STASH.add(new Config.BlockPick("minecraft:" + id, storageColor(id)));
        }
        for (String color : COLORS) {
            STASH.add(new Config.BlockPick("minecraft:" + color + "_shulker_box", 0xFFEC407A));
        }
        amethyst("small_amethyst_bud", 0xFFD1C4E9, false);
        amethyst("medium_amethyst_bud", 0xFFB39DDB, false);
        amethyst("large_amethyst_bud", 0xFF9575CD, true);
        amethyst("amethyst_cluster", 0xFFE040FB, true);
        amethyst("budding_amethyst", 0xFF7E57C2, false);
        amethyst("amethyst_block", 0xFF5E35B1, false);
        for (String id : new String[] {"kelp", "kelp_plant", "cave_vines", "cave_vines_plant", "vine",
                "bamboo", "bamboo_sapling", "cocoa", "sugar_cane", "weeping_vines", "weeping_vines_plant",
                "twisting_vines", "twisting_vines_plant", "cactus", "nether_wart", "sweet_berry_bush",
                "wheat", "carrots", "potatoes", "beetroots", "melon", "pumpkin"}) {
            Config.BlockPick pick = new Config.BlockPick("minecraft:" + id,
                    id.startsWith("weeping") || id.equals("nether_wart") ? 0xFFEF5350 : 0xFF66BB6A);
            pick.on = id.equals("sugar_cane") || id.equals("nether_wart") || id.startsWith("cave");
            PLANTS.add(pick);
        }
    }

    private static int storageColor(String id) {
        return switch (id) {
            case "chest" -> 0xFFFFA726;
            case "trapped_chest" -> 0xFFFF7043;
            case "ender_chest" -> 0xFF26C6DA;
            case "barrel" -> 0xFFBCAAA4;
            case "shulker_box" -> 0xFFEC407A;
            default -> 0xFF90A4AE;
        };
    }

    private static void amethyst(String id, int color, boolean on) {
        Config.BlockPick pick = new Config.BlockPick("minecraft:" + id, color);
        pick.on = on;
        AMETHYST.add(pick);
    }

    /** The user's version of a finder entry, or the default if they never changed it. */
    static Config.BlockPick choice(Config.BlockPick fallback) {
        return Config.finder.getOrDefault(fallback.id, fallback);
    }

    static Config.BlockPick edit(Config.BlockPick fallback) {
        Config.markDirty();
        return Config.finder.computeIfAbsent(fallback.id, id -> {
            Config.BlockPick copy = new Config.BlockPick(id, fallback.color);
            copy.on = fallback.on;
            return copy;
        });
    }

    static Block block(String id) {
        Identifier key = Identifier.tryParse(id);
        return key != null && BuiltInRegistries.BLOCK.containsKey(key)
                ? BuiltInRegistries.BLOCK.getValue(key) : null;
    }

    private static final Map<Block, String> IDS = new HashMap<>();

    static String id(Block block) {
        return IDS.computeIfAbsent(block, b -> BuiltInRegistries.BLOCK.getKey(b).toString());
    }

    static String name(String id) {
        Block block = block(id);
        return block == null ? id : block.getName().getString();
    }

    /** True when every "property=value" in the filter matches. An empty filter matches anything. */
    static boolean matches(BlockState state, String filter) {
        if (filter.isBlank()) {
            return true;
        }
        for (String part : filter.split(",")) {
            String[] pair = part.trim().split("=", 2);
            if (pair.length != 2) {
                continue;
            }
            boolean found = false;
            for (Property<?> property : state.getProperties()) {
                if (property.getName().equals(pair[0].trim())) {
                    found = String.valueOf(state.getValue(property)).equalsIgnoreCase(pair[1].trim());
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    /** Highest "age" the block can have, or -1 if it has no age. */
    static int maxAge(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if (property.getName().equals("age")) {
                int max = 0;
                for (Object value : property.getPossibleValues()) {
                    max = Math.max(max, (Integer) value);
                }
                return max;
            }
        }
        return -1;
    }

    static boolean fullyGrown(BlockState state) {
        int max = maxAge(state);
        return max < 0 || matches(state, "age=" + max);
    }
}
