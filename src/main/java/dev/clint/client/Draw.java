package dev.clint.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** All world drawing. Also remembers what was drawn so the crosshair tooltip can find it. */
final class Draw {
    /** Something on screen that can be pointed at. Smaller priority wins when boxes overlap. */
    record Target(AABB box, int priority, Supplier<List<String>> lines) {
    }

    private record Tracer(Vec3 end, int color) {
    }

    static final List<Target> targets = new ArrayList<>();
    private static final List<Tracer> tracers = new ArrayList<>();
    private static int drawn;
    private static int limit;

    static void clear() {
        targets.clear();
        tracers.clear();
    }

    private static int alpha(int color, double opacity) {
        return ((int) (opacity * 255) << 24) | (color & 0xFFFFFF);
    }

    private static boolean box(AABB box, int color, float width, boolean outline, double fill) {
        if (drawn >= limit) {
            return false;
        }
        drawn++;
        GizmoStyle style = outline && fill > 0
                ? GizmoStyle.strokeAndFill(color, width, alpha(color, fill))
                : outline ? GizmoStyle.stroke(color, width) : GizmoStyle.fill(alpha(color, fill));
        Gizmos.cuboid(box, style).setAlwaysOnTop();
        return true;
    }

    private static AABB shape(Minecraft client, BlockPos pos, BlockState state) {
        VoxelShape shape = state.getShape(client.level, pos);
        return shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos);
    }

    private static double flatSqr(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }

    private static AABB bounds(List<BlockPos> members) {
        AABB all = new AABB(members.get(0));
        for (BlockPos pos : members) {
            all = all.minmax(new AABB(pos));
        }
        return all;
    }

    /** Runs once per tick inside a gizmo collector. */
    static void tick(Minecraft client) {
        clear();
        drawn = 0;
        limit = Modules.PERFORMANCE.get("boxes").integer();
        try (var ignored = client.collectPerTickGizmos()) {
            waypoints(client);
            players(client);
            chunkBoxes(client);
            spots(client);
            builder(client);
            BlockPos[] dig = Digger.bounds();
            if (dig != null) {
                box(new AABB(dig[0].getX(), dig[0].getY(), dig[0].getZ(), dig[1].getX() + 1,
                        dig[1].getY() + 1, dig[1].getZ() + 1), 0xFFFF5252, 2f, true, 0.04);
            }
            groups(client);
            blockEsp(client);
            if (Modules.FREECAM.enabled && Modules.FREECAM.get("marker").on()) {
                box(client.player.getBoundingBox(), 0xFFFFFFFF, 2, true, 0.15);
            }
        }
    }

    /** Tracers follow the camera, so they are redrawn every frame. */
    static void frame(Minecraft client) {
        if (tracers.isEmpty() || client.player == null) {
            return;
        }
        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 eye = Modules.FREECAM.enabled ? Freecam.position() : client.player.getEyePosition(partial);
        Vec3 look = Modules.FREECAM.enabled ? Freecam.look() : client.player.getViewVector(partial);
        Vec3 start = eye.add(look.scale(0.5));
        try (var ignored = client.levelRenderer.collectPerFrameGizmos()) {
            for (Tracer tracer : tracers) {
                Gizmos.line(start, tracer.end, tracer.color, 1.5f).setAlwaysOnTop();
            }
        }
    }

    private static void blockEsp(Minecraft client) {
        if (!Modules.BLOCK.enabled) {
            return;
        }
        Module m = Modules.BLOCK;
        Map<String, Config.BlockPick> byId = new HashMap<>();
        Config.picks.stream().filter(p -> p.on).forEach(p -> byId.put(p.id, p));
        double min = m.get("min").num(), max = m.get("max").num();
        BlockPos player = client.player.blockPosition();
        List<BlockPos> found = new ArrayList<>();
        for (Scanner.ChunkData data : Scanner.chunks.values()) {
            for (BlockPos pos : data.hits) {
                double distance = flatSqr(pos, player);
                if (distance < min * min || distance > max * max) {
                    continue;
                }
                // Read the live state so broken or changed blocks disappear at once.
                BlockState state = client.level.getBlockState(pos);
                Config.BlockPick pick = byId.get(BlockEsp.id(state.getBlock()));
                if (pick != null && BlockEsp.matches(state, pick.state)) {
                    found.add(pos);
                }
            }
        }
        found.sort(Comparator.comparingDouble(pos -> pos.distSqr(player)));
        String mode = m.get("mode").text();
        float width = (float) m.get("width").num();
        double fill = m.get("fill").num();
        if (mode.equals("Grouped")) {
            Map<String, List<Clustering.Point>> kinds = new HashMap<>();
            for (BlockPos pos : found) {
                kinds.computeIfAbsent(BlockEsp.id(client.level.getBlockState(pos).getBlock()),
                        k -> new ArrayList<>()).add(new Clustering.Point(pos.getX(), pos.getY(), pos.getZ()));
            }
            kinds.forEach((id, points) -> {
                for (var cluster : Clustering.group(points, m.get("group").integer())) {
                    var members = cluster.stream().map(p -> new BlockPos(p.x(), p.y(), p.z())).toList();
                    AABB box = bounds(members);
                    if (box(box, byId.get(id).color, width, true, 0)) {
                        targets.add(new Target(box, 1, () -> List.of(BlockEsp.name(id), cluster.size()
                                + " in this group", "Block ESP")));
                    }
                }
            });
            return;
        }
        for (BlockPos pos : found) {
            BlockState state = client.level.getBlockState(pos);
            Config.BlockPick pick = byId.get(BlockEsp.id(state.getBlock()));
            AABB box = shape(client, pos, state);
            boolean shown = switch (mode) {
                case "Filled" -> box(box, pick.color, width, false, fill);
                case "Outline+Fill" -> box(box, pick.color, width, true, fill);
                default -> box(box, pick.color, width, true, 0);
            };
            if (!shown) {
                break;
            }
            if (mode.equals("Tracers")) {
                tracers.add(new Tracer(box.getCenter(), pick.color));
            }
            targets.add(new Target(box, 0, () -> Inspector.block(client, pos)));
        }
    }

    private static void groups(Minecraft client) {
        if (Modules.STASH.enabled) {
            group(client, Finders.stashes, BlockEsp.STASH, Modules.STASH.get("distance").num(),
                    Modules.STASH.get("mode").text().equals("Grouped"));
        }
        if (Modules.AMETHYST.enabled) {
            group(client, Finders.crystals, BlockEsp.AMETHYST, Modules.AMETHYST.get("distance").num(), false);
        }
        if (Modules.PLANT.enabled) {
            group(client, Finders.plants, BlockEsp.PLANTS, Modules.PLANT.get("distance").num(), false);
        }
    }

    private static void group(Minecraft client, List<Finders.Group> groups, List<Config.BlockPick> entries,
                              double distance, boolean together) {
        Map<String, Integer> colors = new HashMap<>();
        entries.stream().map(BlockEsp::choice).forEach(p -> colors.put(p.id, p.color));
        BlockPos player = client.player.blockPosition();
        for (Finders.Group group : groups) {
            if (flatSqr(group.center(), player) > distance * distance) {
                continue;
            }
            if (together) {
                AABB box = bounds(group.members());
                String id = group.counts().keySet().iterator().next();
                if (box(box, colors.getOrDefault(id, 0xFFFFFFFF), 2.5f, true, 0)) {
                    targets.add(new Target(box, 1, () -> Inspector.group(client, group)));
                }
                continue;
            }
            for (BlockPos pos : group.members()) {
                BlockState state = client.level.getBlockState(pos);
                Integer color = colors.get(BlockEsp.id(state.getBlock()));
                if (color == null) {
                    continue;
                }
                AABB box = shape(client, pos, state);
                if (!box(box, color, 2, true, 0)) {
                    return;
                }
                targets.add(new Target(box, 0, () -> Inspector.block(client, pos)));
            }
        }
    }

    private static void chunkBoxes(Minecraft client) {
        if (!Modules.CHUNKS.enabled) {
            return;
        }
        Module m = Modules.CHUNKS;
        String dimension = client.level.dimension().identifier().toString();
        double distance = m.get("distance").num();
        double half = m.get("height").num() / 2;
        int minimum = Finders.minimumLevel();
        for (Finders.ChunkResult chunk : Finders.chunkResults.values()) {
            double dx = chunk.x * 16 + 8 - client.player.getX();
            double dz = chunk.z * 16 + 8 - client.player.getZ();
            boolean marked = chunk.marked();
            if (!dimension.equals(chunk.dimension) || dx * dx + dz * dz > distance * distance
                    || (!marked && (chunk.confidence().ordinal() < minimum || chunk.dismissed()))) {
                continue;
            }
            int color = marked ? m.get("c_marked").color()
                    : m.get("c_" + chunk.confidence().name().toLowerCase(java.util.Locale.ROOT)).color();
            double y = Math.floor(client.player.getY());
            AABB box = new AABB(chunk.x * 16, client.level.getMinY(), chunk.z * 16, chunk.x * 16 + 16, y + half, chunk.z * 16 + 16);
            if (box(box, alpha(color, m.get("opacity").num()), (float) m.get("width").num(), true,
                    m.get("fill_on").on() ? m.get("fill").num() : 0)) {
                targets.add(new Target(box, 3, () -> Inspector.chunk(client, chunk)));
            }
        }
    }

    private static void spots(Minecraft client) {
        if (!Modules.SPOTS.enabled) {
            return;
        }
        int color = Modules.SPOTS.get("color").color();
        for (SpotFinder.Spot spot : SpotFinder.best(client)) {
            AABB box = new AABB(spot.x() * 16, spot.floor(), spot.z() * 16,
                    spot.x() * 16 + 16, spot.top(), spot.z() * 16 + 16);
            if (!box(box, color, 2, true, 0.08)) {
                return;
            }
            targets.add(new Target(box, 4, () -> List.of("Base spot", "Chunk " + spot.x() + ", " + spot.z(),
                    "Open blocks: " + spot.open(), "Y " + spot.floor() + " to " + (spot.top() - 1),
                    "Distance: " + Math.round(SpotFinder.distance(client, spot)) + " blocks")));
        }
    }

    /** Preview of the next blocks the builder will place. */
    private static void builder(Minecraft client) {
        if (!Builder.placed()) {
            return;
        }
        for (Builder.Job job : Builder.layer.stream().limit(200).toList()) {
            if (client.level.getBlockState(job.pos()).canBeReplaced()) {
                box(new AABB(job.pos()), 0xFF40C4FF, 1.5f, true, 0.08);
            }
        }
    }

    private static void players(Minecraft client) {
        if (!Modules.RADAR.enabled || !Modules.RADAR.get("boxes").on()) {
            return;
        }
        for (var player : Radar.players(client)) {
            boolean friend = Radar.isFriend(player.getName().getString());
            if (friend || player.getUUID().equals(Radar.selected)) {
                box(player.getBoundingBox(), friend ? Modules.RADAR.get("friend").color() : 0xFFFFFFFF, 2, true, 0);
            }
        }
    }

    private static void waypoints(Minecraft client) {
        if (!Modules.WAYPOINTS.enabled) {
            return;
        }
        String dimension = client.level.dimension().identifier().toString();
        double distance = Modules.WAYPOINTS.get("distance").num();
        for (Store.Waypoint w : Store.data.waypoints) {
            double dx = w.x + 0.5 - client.player.getX(), dz = w.z + 0.5 - client.player.getZ();
            double flat = Math.sqrt(dx * dx + dz * dz);
            if (!w.on || !w.dimension.equals(dimension) || flat > distance) {
                continue;
            }
            AABB box = new AABB(new BlockPos(w.x, w.y, w.z));
            if (box(box, w.color, 2, true, 0.25)) {
                Gizmos.line(new Vec3(w.x + 0.5, w.y + 1, w.z + 0.5), new Vec3(w.x + 0.5, w.y + 80, w.z + 0.5),
                        w.color, 3f).setAlwaysOnTop();
                targets.add(new Target(box, 2, () -> List.of(w.name, "Waypoint: " + w.category,
                        "X " + w.x + "  Y " + w.y + "  Z " + w.z, "Distance: " + Math.round(flat) + " blocks")));
            }
        }
    }
}
