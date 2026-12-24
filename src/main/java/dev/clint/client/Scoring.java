package dev.clint.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Heuristic suspicion score from block counts. Pure Java so it can be tested without the game. */
public final class Scoring {
    public record Result(int score, List<String> reasons) {
    }

    private record Signal(String name, Set<String> ids, String suffix, int points, int perExtra, int cap) {
        int count(Map<String, Integer> counts, Set<String> excluded) {
            int total = 0;
            for (var entry : counts.entrySet()) {
                String id = entry.getKey();
                if (!excluded.contains(id) && (ids.contains(id) || (suffix != null && id.endsWith(suffix)))) {
                    total += entry.getValue();
                }
            }
            return total;
        }
    }

    private static Set<String> mc(String... names) {
        var set = new java.util.HashSet<String>();
        for (String name : names) {
            set.add("minecraft:" + name);
        }
        return set;
    }

    private static final List<Signal> SIGNALS = List.of(
            new Signal("shulker boxes", Set.of(), "shulker_box", 40, 4, 60),
            new Signal("beacon", mc("beacon"), null, 40, 2, 45),
            new Signal("ender chests", mc("ender_chest"), null, 25, 3, 35),
            new Signal("chests and barrels", mc("chest", "trapped_chest", "barrel"), null, 6, 3, 30),
            new Signal("hoppers and droppers", mc("hopper", "dropper", "dispenser", "crafter"), null, 12, 2, 25),
            new Signal("furnaces", mc("furnace", "blast_furnace", "smoker"), null, 6, 2, 15),
            new Signal("workstations", mc("crafting_table", "anvil", "chipped_anvil", "damaged_anvil",
                    "enchanting_table", "brewing_stand", "smithing_table", "stonecutter", "grindstone"),
                    null, 10, 3, 25),
            new Signal("beds", Set.of(), "_bed", 8, 2, 14),
            new Signal("redstone parts", mc("redstone_wire", "repeater", "comparator", "observer", "piston",
                    "sticky_piston", "redstone_torch", "redstone_wall_torch", "redstone_lamp"), null, 15, 1, 30),
            new Signal("torches and lanterns", mc("torch", "wall_torch", "lantern", "soul_torch",
                    "soul_wall_torch", "soul_lantern"), null, 3, 1, 12),
            new Signal("concrete", Set.of(), "_concrete", 10, 1, 25),
            new Signal("glass", mc("glass", "glass_pane"), "_stained_glass", 6, 1, 15),
            new Signal("nether portal or respawn anchor", mc("nether_portal", "respawn_anchor"), null, 8, 0, 8),
            new Signal("farm blocks", mc("farmland", "nether_wart", "composter"), null, 4, 1, 10),
            new Signal("scaffolding and ladders", mc("scaffolding", "ladder"), null, 4, 1, 10));

    private record Natural(String name, Set<String> markers, int penalty) {
    }

    /** Blocks that usually mean a generated structure rather than a player. */
    private static final List<Natural> NATURAL = List.of(
            new Natural("village", mc("bell"), 25),
            new Natural("dungeon", mc("spawner"), 30),
            new Natural("trial chamber", mc("trial_spawner", "vault"), 45),
            new Natural("ancient city", mc("reinforced_deepslate", "sculk_shrieker"), 40),
            new Natural("stronghold", mc("end_portal_frame", "infested_stone_bricks"), 30),
            new Natural("mineshaft", mc("cobweb"), 20));

    public static Result score(Map<String, Integer> counts, Set<String> excluded, double sensitivity) {
        int score = 0;
        int kinds = 0;
        List<String> reasons = new ArrayList<>();
        for (Signal signal : SIGNALS) {
            int count = signal.count(counts, excluded);
            if (count == 0) {
                continue;
            }
            int points = Math.min(signal.cap, signal.points + signal.perExtra * (count - 1));
            score += points;
            kinds++;
            reasons.add(count + " " + signal.name + " (+" + points + ")");
        }
        if (kinds >= 3) {
            int bonus = Math.min(20, (kinds - 2) * 6);
            score += bonus;
            reasons.add(kinds + " different kinds of player-style blocks (+" + bonus + ")");
        }
        for (Natural natural : NATURAL) {
            boolean present = natural.markers.stream().anyMatch(id -> counts.getOrDefault(id, 0) > 0);
            if (present && score > 0) {
                score -= natural.penalty;
                reasons.add("may be a natural " + natural.name + " (-" + natural.penalty + ")");
            }
        }
        score = (int) Math.round(Math.max(0, score) * sensitivity);
        return new Result(Math.min(100, score), reasons);
    }

    /** True if the block takes part in scoring, so the scanner should record it. */
    public static boolean isRelevant(String id) {
        for (Signal signal : SIGNALS) {
            if (signal.ids.contains(id) || (signal.suffix != null && id.endsWith(signal.suffix))) {
                return true;
            }
        }
        for (Natural natural : NATURAL) {
            if (natural.markers.contains(id)) {
                return true;
            }
        }
        return false;
    }
}
