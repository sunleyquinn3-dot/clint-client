package dev.clint.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Looks for loaded chunks with little open space just above the bedrock floor.
 * Air and fluids both count as open, so natural caves and dug tunnels are treated the same.
 */
final class SpotFinder {
    record Spot(int x, int z, int open, int floor, int top) {
    }

    /** Bedrock fills the bottom five layers of the Overworld and Nether. */
    private static final int BEDROCK_LAYERS = 5;
    private static final int CHUNKS_PER_TICK = 4;

    static final Map<Long, Spot> scanned = new HashMap<>();
    private static final ArrayDeque<Long> queue = new ArrayDeque<>();
    private static long nextRound;
    private static int lastHeight;

    static void clear() {
        scanned.clear();
        queue.clear();
        nextRound = 0;
    }

    static boolean supported(Minecraft client) {
        return !client.level.dimension().identifier().toString().equals("minecraft:the_end");
    }

    /** Chunks within the limit, clearest first and then nearest. */
    static List<Spot> best(Minecraft client) {
        int limit = Modules.SPOTS.get("open").integer();
        List<Spot> out = new ArrayList<>();
        scanned.values().stream().filter(s -> s.open() <= limit).forEach(out::add);
        out.sort(Comparator.comparingInt(Spot::open).thenComparingDouble(s -> distance(client, s)));
        return out;
    }

    static double distance(Minecraft client, Spot spot) {
        double dx = spot.x() * 16 + 8 - client.player.getX();
        double dz = spot.z() * 16 + 8 - client.player.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    static void tick(Minecraft client) {
        if (!Modules.SPOTS.enabled || !supported(client)) {
            clear();
            return;
        }
        int height = Modules.SPOTS.get("height").integer();
        if (height != lastHeight) {
            lastHeight = height;
            clear();
        }
        int radius = Math.min(Modules.SPOTS.get("radius").integer(),
                client.options.getEffectiveRenderDistance());
        ChunkPos center = client.player.chunkPosition();
        long now = System.currentTimeMillis();
        if (queue.isEmpty() && now >= nextRound) {
            nextRound = now + 10_000;
            scanned.values().removeIf(s -> Math.abs(s.x() - center.x) > radius
                    || Math.abs(s.z() - center.z) > radius);
            List<Long> order = new ArrayList<>();
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    order.add(ChunkPos.asLong(center.x + dx, center.z + dz));
                }
            }
            order.sort(Comparator.comparingInt(k ->
                    Math.abs(ChunkPos.getX(k) - center.x) + Math.abs(ChunkPos.getZ(k) - center.z)));
            queue.addAll(order);
        }
        for (int i = 0; i < CHUNKS_PER_TICK && !queue.isEmpty(); i++) {
            scan(client, queue.poll(), height);
        }
    }

    private static void scan(Minecraft client, long key, int height) {
        int x = ChunkPos.getX(key), z = ChunkPos.getZ(key);
        LevelChunk chunk = client.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
        if (chunk == null) {
            scanned.remove(key);
            return;
        }
        int floor = client.level.getMinY() + BEDROCK_LAYERS;
        int open = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = floor; y < floor + height; y++) {
            for (int bx = 0; bx < 16; bx++) {
                for (int bz = 0; bz < 16; bz++) {
                    BlockState state = chunk.getBlockState(pos.set(x * 16 + bx, y, z * 16 + bz));
                    if (state.isAir() || !state.getFluidState().isEmpty()) {
                        open++;
                    }
                }
            }
        }
        scanned.put(key, new Spot(x, z, open, floor, floor + height));
    }
}
