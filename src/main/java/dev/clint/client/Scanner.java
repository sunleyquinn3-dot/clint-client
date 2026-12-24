package dev.clint.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * One incremental scanner shared by every module. Runs on the client thread only,
 * a few chunks per tick, and records the positions of blocks that some module wants.
 */
final class Scanner {
    static final class ChunkData {
        final List<BlockPos> hits = new ArrayList<>();
        /** Counts of blocks that take part in scoring, by block id. */
        final Map<String, Integer> counts = new HashMap<>();
        long scanned;
    }

    static final Map<Long, ChunkData> chunks = new HashMap<>();
    private static final LinkedHashSet<Long> fresh = new LinkedHashSet<>();
    private static final ArrayDeque<Long> queue = new ArrayDeque<>();
    private static Set<Block> wanted = Set.of();
    private static boolean scoring;
    private static int stored;
    private static long nextRound;

    /** Chunks scanned since the finders last looked. */
    static final Set<Long> changed = new LinkedHashSet<>();

    static void clear() {
        chunks.clear();
        fresh.clear();
        queue.clear();
        changed.clear();
        stored = 0;
        nextRound = 0;
    }

    static void chunkLoaded(ChunkPos pos) {
        fresh.add(ChunkPos.asLong(pos.x, pos.z));
    }

    static void chunkUnloaded(ChunkPos pos) {
        long key = ChunkPos.asLong(pos.x, pos.z);
        fresh.remove(key);
        remove(key);
    }

    private static void remove(long key) {
        ChunkData old = chunks.remove(key);
        if (old != null) {
            stored -= old.hits.size();
        }
    }

    /** Call when selections change so stale results disappear at once. */
    static void reconfigure() {
        Set<Block> next = new java.util.HashSet<>();
        if (Modules.BLOCK.enabled) {
            Config.picks.stream().filter(p -> p.on).forEach(p -> add(next, p.id));
        }
        addFinder(next, Modules.STASH, BlockEsp.STASH);
        addFinder(next, Modules.AMETHYST, BlockEsp.AMETHYST);
        addFinder(next, Modules.PLANT, BlockEsp.PLANTS);
        boolean score = Modules.BASE.enabled || Modules.CHUNKS.enabled;
        if (!next.equals(wanted) || score != scoring) {
            wanted = next;
            scoring = score;
            clear();
        }
    }

    private static void addFinder(Set<Block> set, Module module, List<Config.BlockPick> entries) {
        if (module.enabled) {
            entries.stream().map(BlockEsp::choice).filter(p -> p.on).forEach(p -> add(set, p.id));
        }
    }

    private static void add(Set<Block> set, String id) {
        Block block = BlockEsp.block(id);
        if (block != null) {
            set.add(block);
        }
    }

    static boolean active() {
        return !wanted.isEmpty() || scoring;
    }

    static void tick(Minecraft client) {
        if (!active()) {
            return;
        }
        int radius = Math.min(Modules.PERFORMANCE.get("radius").integer(),
                client.options.getEffectiveRenderDistance());
        ChunkPos center = client.player.chunkPosition();
        long now = System.currentTimeMillis();
        if (queue.isEmpty() && fresh.isEmpty() && now >= nextRound) {
            nextRound = now + Modules.PERFORMANCE.get("interval").integer() * 1000L;
            chunks.keySet().stream().filter(k -> outside(k, center, radius)).toList().forEach(Scanner::remove);
            List<Long> order = new ArrayList<>();
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    order.add(ChunkPos.asLong(center.x + dx, center.z + dz));
                }
            }
            order.sort(java.util.Comparator.comparingInt(k ->
                    Math.abs(ChunkPos.getX(k) - center.x) + Math.abs(ChunkPos.getZ(k) - center.z)));
            queue.addAll(order);
        }
        int budget = Modules.PERFORMANCE.get("budget").integer();
        long deadline = System.nanoTime() + 6_000_000L;
        while (budget-- > 0 && System.nanoTime() < deadline) {
            Long key = null;
            if (!fresh.isEmpty()) {
                var iterator = fresh.iterator();
                key = iterator.next();
                iterator.remove();
            } else {
                key = queue.poll();
            }
            if (key == null) {
                return;
            }
            if (!outside(key, center, radius)) {
                scan(client, key);
            }
        }
    }

    private static boolean outside(long key, ChunkPos center, int radius) {
        return Math.abs(ChunkPos.getX(key) - center.x) > radius || Math.abs(ChunkPos.getZ(key) - center.z) > radius;
    }

    private static final Map<Block, Boolean> relevance = new HashMap<>();

    private static boolean relevant(Block block) {
        return relevance.computeIfAbsent(block, b -> Scoring.isRelevant(BlockEsp.id(b)));
    }

    private static boolean interesting(BlockState state) {
        return wanted.contains(state.getBlock())
                || (scoring && !state.isAir() && relevant(state.getBlock()));
    }

    private static void scan(Minecraft client, long key) {
        LevelChunk chunk = client.level.getChunkSource()
                .getChunk(ChunkPos.getX(key), ChunkPos.getZ(key), ChunkStatus.FULL, false);
        remove(key);
        changed.add(key);
        if (chunk == null) {
            return;
        }
        ChunkData data = new ChunkData();
        data.scanned = System.currentTimeMillis();
        int limit = Modules.PERFORMANCE.get("memory").integer();
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            // The palette check skips sections that cannot contain anything wanted.
            if (section.hasOnlyAir() || !section.maybeHas(Scanner::interesting)) {
                continue;
            }
            int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        if (state.isAir()) {
                            continue;
                        }
                        Block block = state.getBlock();
                        boolean counts = scoring && relevant(block);
                        if (counts) {
                            data.counts.merge(BlockEsp.id(block), 1, Integer::sum);
                        }
                        boolean keep = counts || wanted.contains(block);
                        if (keep && stored + data.hits.size() < limit) {
                            data.hits.add(new BlockPos(chunk.getPos().getMinBlockX() + x, baseY + y,
                                    chunk.getPos().getMinBlockZ() + z));
                        }
                    }
                }
            }
        }
        stored += data.hits.size();
        chunks.put(key, data);
    }
}
