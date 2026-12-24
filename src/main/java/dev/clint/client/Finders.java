package dev.clint.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/** Turns scanner results into chunk scores, groups and discovery records. */
final class Finders {
    static final class ChunkResult {
        final int x, z;
        String dimension;
        int score, y;
        List<String> reasons = List.of();
        Map<String, Integer> counts = Map.of();
        long first, last;

        ChunkResult(int x, int z) {
            this.x = x;
            this.z = z;
        }

        String key() {
            return dimension + "|" + x + "|" + z;
        }

        boolean marked() {
            return Store.data.markedChunks.contains(key());
        }

        Confidence confidence() {
            boolean confirmed = Store.data.discoveries.stream().anyMatch(d -> d.confirmed
                    && d.dimension.equals(dimension) && (d.x >> 4) == x && (d.z >> 4) == z);
            return Confidence.of(score, Modules.BASE.get("possible").integer(),
                    Modules.BASE.get("likely").integer(), confirmed);
        }

        boolean dismissed() {
            return Store.data.discoveries.stream().anyMatch(d -> d.falsePositive
                    && d.dimension.equals(dimension) && (d.x >> 4) == x && (d.z >> 4) == z);
        }
    }

    record Group(String category, List<BlockPos> members, Map<String, Integer> counts, BlockPos center,
                 int score) {
        Confidence confidence() {
            return Confidence.of(score, Modules.BASE.get("possible").integer(),
                    Modules.BASE.get("likely").integer(), false);
        }
    }

    static final Map<Long, ChunkResult> chunkResults = new HashMap<>();
    static final List<Group> stashes = new ArrayList<>();
    static final List<Group> crystals = new ArrayList<>();
    static final List<Group> plants = new ArrayList<>();
    private static long nextRun;

    static void clear() {
        chunkResults.clear();
        stashes.clear();
        crystals.clear();
        plants.clear();
        nextRun = 0;
    }

    static void tick(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now < nextRun) {
            return;
        }
        nextRun = now + 1000;
        String dimension = client.level.dimension().identifier().toString();
        Set<String> excluded = Set.copyOf(Config.excluded);

        scoreChunks(dimension, excluded, now);
        restoreMarks(client, dimension, now);

        stashes.clear();
        crystals.clear();
        plants.clear();
        if (Modules.BASE.enabled) {
            findBases(client, dimension, excluded);
        }
        if (Modules.STASH.enabled) {
            find(client, dimension, stashes, "Storage", BlockEsp.STASH, Modules.STASH,
                    Modules.STASH.get("minimum").integer(), "n_stash");
        }
        if (Modules.AMETHYST.enabled) {
            find(client, dimension, crystals, "Amethyst", BlockEsp.AMETHYST, Modules.AMETHYST, 1, "n_amethyst");
        }
        if (Modules.PLANT.enabled) {
            find(client, dimension, plants, "Plants", BlockEsp.PLANTS, Modules.PLANT,
                    Modules.PLANT.get("minimum").integer(), "n_plant");
        }
    }

    private static void scoreChunks(String dimension, Set<String> excluded, long now) {
        double sensitivity = Modules.BASE.get("sensitivity").num();
        for (long key : Scanner.changed) {
            Scanner.ChunkData data = Scanner.chunks.get(key);
            if (data == null) {
                continue;
            }
            Scoring.Result result = Scoring.score(data.counts, excluded, sensitivity);
            ChunkResult chunk = chunkResults.get(key);
            if (result.score() == 0) {
                if (chunk != null && !chunk.marked()) {
                    chunkResults.remove(key);
                }
                continue;
            }
            if (chunk == null) {
                chunk = new ChunkResult(ChunkPos.getX(key), ChunkPos.getZ(key));
                chunk.first = now;
                chunkResults.put(key, chunk);
            }
            boolean upgraded = chunk.reasons.isEmpty();
            Confidence before = upgraded ? null : chunk.confidence();
            chunk.dimension = dimension;
            chunk.score = result.score();
            chunk.reasons = result.reasons();
            chunk.counts = new TreeMap<>(data.counts);
            chunk.y = data.hits.isEmpty() ? 64 : data.hits.get(data.hits.size() / 2).getY();
            chunk.last = now;
            Confidence level = chunk.confidence();
            if (Modules.CHUNKS.enabled && (upgraded || level.ordinal() > before.ordinal())
                    && level.ordinal() >= minimumLevel()) {
                Notify.discovery("n_base", "Suspicious chunk found", level,
                        "Chunk " + chunk.x + ", " + chunk.z,
                        "X " + (chunk.x * 16 + 8) + "  Z " + (chunk.z * 16 + 8), "chunk" + chunk.key() + level);
            }
        }
        Scanner.changed.clear();
        long expiry = Modules.CHUNKS.get("expire").integer() * 60_000L;
        chunkResults.entrySet().removeIf(e -> !e.getValue().marked()
                && !Scanner.chunks.containsKey(e.getKey()) && now - e.getValue().last > expiry);
    }

    private static void restoreMarks(Minecraft client, String dimension, long now) {
        for (String mark : Store.data.markedChunks) {
            String[] part = mark.split("\\|");
            if (part.length != 3 || !part[0].equals(dimension)) {
                continue;
            }
            try {
                int x = Integer.parseInt(part[1]), z = Integer.parseInt(part[2]);
                chunkResults.computeIfAbsent(ChunkPos.asLong(x, z), key -> {
                    ChunkResult chunk = new ChunkResult(x, z);
                    chunk.dimension = dimension;
                    chunk.first = chunk.last = now;
                    chunk.y = client.player.getBlockY();
                    return chunk;
                });
            } catch (NumberFormatException e) {
                Config.LOG.warn("Ignoring a bad chunk mark: {}", mark);
            }
        }
    }

    static int minimumLevel() {
        String name = Modules.CHUNKS.get("minimum").text();
        for (Confidence c : Confidence.values()) {
            if (c.label.equals(name)) {
                return c.ordinal();
            }
        }
        return 1;
    }

    /** Clusters building-related blocks across chunk borders and scores each cluster. */
    private static void findBases(Minecraft client, String dimension, Set<String> excluded) {
        // Cluster 4x4x4 cells rather than single blocks so dense builds stay cheap.
        Map<Clustering.Point, List<BlockPos>> cells = new HashMap<>();
        for (Scanner.ChunkData data : Scanner.chunks.values()) {
            for (BlockPos pos : data.hits) {
                String id = BlockEsp.id(client.level.getBlockState(pos).getBlock());
                if (Scoring.isRelevant(id) && !excluded.contains(id)) {
                    cells.computeIfAbsent(new Clustering.Point(pos.getX() & ~3, pos.getY() & ~3,
                            pos.getZ() & ~3), k -> new ArrayList<>()).add(pos);
                }
            }
        }
        int distance = Modules.BASE.get("group").integer();
        for (List<Clustering.Point> cluster : Clustering.group(new ArrayList<>(cells.keySet()), distance)) {
            List<BlockPos> members = new ArrayList<>();
            cluster.forEach(p -> members.addAll(cells.get(p)));
            Map<String, Integer> counts = count(client, members);
            Scoring.Result result = Scoring.score(counts, excluded, Modules.BASE.get("sensitivity").num());
            if (result.score() >= Modules.BASE.get("record").integer()) {
                record(dimension, "Possible base", center(members), result.score(), result.reasons(), counts,
                        distance, "n_base");
            }
        }
    }

    private static boolean wanted(BlockState state, Set<String> on, Module module) {
        String id = BlockEsp.id(state.getBlock());
        if (!on.contains(id)) {
            return false;
        }
        if (module == Modules.PLANT) {
            if (module.get("grown").on() && !BlockEsp.fullyGrown(state)) {
                return false;
            }
            if (module.get("berries").on() && id.startsWith("minecraft:cave_vines")
                    && !BlockEsp.matches(state, "berries=true")) {
                return false;
            }
        }
        return true;
    }

    private static void find(Minecraft client, String dimension, List<Group> out, String category,
                             List<Config.BlockPick> entries, Module module, int minimum, String toggle) {
        Set<String> on = entries.stream().map(BlockEsp::choice).filter(p -> p.on).map(p -> p.id)
                .collect(java.util.stream.Collectors.toSet());
        List<Clustering.Point> points = new ArrayList<>();
        for (Scanner.ChunkData data : Scanner.chunks.values()) {
            for (BlockPos pos : data.hits) {
                if (wanted(client.level.getBlockState(pos), on, module)) {
                    points.add(new Clustering.Point(pos.getX(), pos.getY(), pos.getZ()));
                }
            }
        }
        int distance = module.get("group").integer();
        for (List<Clustering.Point> cluster : Clustering.group(points, distance)) {
            if (cluster.size() < minimum) {
                continue;
            }
            List<BlockPos> members = cluster.stream().map(p -> new BlockPos(p.x(), p.y(), p.z())).toList();
            Map<String, Integer> counts = count(client, members);
            // Crystals and plants grow by themselves, so they are always weak evidence.
            int score = module == Modules.STASH
                    ? Scoring.score(counts, Set.copyOf(Config.excluded), 1.0).score() : 5;
            BlockPos center = center(members);
            out.add(new Group(category, members, counts, center, score));
            List<String> reasons = new ArrayList<>();
            reasons.add(members.size() + " matching blocks within " + distance + " blocks of each other");
            if (module != Modules.STASH) {
                reasons.add("grows naturally, so this is weak evidence of a player");
            }
            record(dimension, category, center, score, reasons, counts, Math.max(distance, 16), toggle);
        }
        out.sort(Comparator.comparingInt((Group g) -> g.members.size()).reversed());
    }

    private static Map<String, Integer> count(Minecraft client, List<BlockPos> members) {
        Map<String, Integer> counts = new TreeMap<>();
        for (BlockPos pos : members) {
            counts.merge(BlockEsp.id(client.level.getBlockState(pos).getBlock()), 1, Integer::sum);
        }
        return counts;
    }

    private static BlockPos center(List<BlockPos> members) {
        long x = 0, y = 0, z = 0;
        for (BlockPos pos : members) {
            x += pos.getX();
            y += pos.getY();
            z += pos.getZ();
        }
        int n = members.size();
        return new BlockPos((int) Math.floorDiv(x, n), (int) Math.floorDiv(y, n), (int) Math.floorDiv(z, n));
    }

    /** Creates or refreshes a discovery. Nearby findings of one category share a record. */
    private static void record(String dimension, String category, BlockPos pos, int score, List<String> reasons,
                               Map<String, Integer> counts, int distance, String toggle) {
        if (!Store.isOpen()) {
            return;
        }
        long now = System.currentTimeMillis();
        Store.Discovery found = null;
        for (Store.Discovery d : Store.data.discoveries) {
            double dx = d.x - pos.getX(), dy = d.y - pos.getY(), dz = d.z - pos.getZ();
            if (d.category.equals(category) && d.dimension.equals(dimension)
                    && dx * dx + dy * dy + dz * dz <= (double) distance * distance) {
                found = d;
                break;
            }
        }
        boolean fresh = found == null;
        Confidence before = null;
        if (fresh) {
            if (Store.data.discoveries.size() >= 2000) {
                return;
            }
            found = new Store.Discovery();
            found.category = category;
            found.name = category + " " + found.id;
            found.dimension = dimension;
            found.first = now;
            found.x = pos.getX();
            found.y = pos.getY();
            found.z = pos.getZ();
            Store.data.discoveries.add(found);
        } else {
            before = found.confidence();
        }
        List<String> blocks = counts.entrySet().stream()
                .map(e -> e.getValue() + " x " + BlockEsp.name(e.getKey())).toList();
        boolean changed = fresh || score != found.score || !blocks.equals(found.blocks);
        found.score = score;
        found.reasons = new ArrayList<>(reasons);
        found.blocks = new ArrayList<>(blocks);
        found.last = now;
        if (changed) {
            Store.markDirty();
        }
        Confidence level = found.confidence();
        if (!found.falsePositive && (fresh || level.ordinal() > before.ordinal())) {
            String title = switch (category) {
                case "Storage" -> "Storage detected";
                case "Amethyst" -> "Amethyst found";
                case "Plants" -> "Plants detected";
                default -> "Possible base found";
            };
            Notify.discovery(toggle, title, level, blocks.isEmpty() ? category : blocks.get(0),
                    "X " + found.x + "  Y " + found.y + "  Z " + found.z, found.id + level);
        }
    }
}
