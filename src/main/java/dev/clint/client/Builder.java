package dev.clint.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Builds a schematic from the bottom up using ordinary block placement. It walks in a straight
 * line over safe ground; it does not pathfind, climb, scaffold, break blocks or buy anything.
 */
final class Builder {
    record Job(BlockPos pos, Litematic.Cell cell, Block block) {
    }

    /** A schematic block that can be placed, looked up once when the file is loaded. */
    private record Part(Litematic.Cell cell, Block block) {
    }

    static String status = "No schematic loaded";
    static String loaded = "";
    static final Map<String, Integer> skipped = new TreeMap<>();
    static final Map<String, Integer> remaining = new TreeMap<>();
    static List<Job> layer = List.of();
    static int blocked;
    private static List<Part> parts = List.of();
    private static BlockPos origin;
    private static final Set<BlockPos> attempted = new HashSet<>();
    private static int wait, sinceSurvey, sinceRetry, stuck;
    private static double lastX, lastZ;
    private static boolean walking;

    static Path folder() {
        return FabricLoader.getInstance().getGameDir().resolve("schematics");
    }

    static List<String> files() {
        try {
            Files.createDirectories(folder());
            try (Stream<Path> paths = Files.list(folder())) {
                return paths.map(p -> p.getFileName().toString())
                        .filter(n -> n.endsWith(".litematic")).sorted().toList();
            }
        } catch (IOException e) {
            Config.LOG.warn("Could not list schematics", e);
            return List.of();
        }
    }

    static void load(String name) {
        try (InputStream in = Files.newInputStream(folder().resolve(name))) {
            List<Litematic.Cell> read = Litematic.read(in);
            stop(Minecraft.getInstance());
            List<Part> usable = new ArrayList<>();
            Map<String, Integer> unusable = new TreeMap<>();
            for (Litematic.Cell cell : read) {
                Block block = BlockEsp.block(cell.id());
                String problem = reason(cell, block);
                if (problem == null) {
                    usable.add(new Part(cell, block));
                } else {
                    unusable.merge(BlockEsp.name(cell.id()) + ": " + problem, 1, Integer::sum);
                }
            }
            parts = usable;
            loaded = name;
            origin = null;
            layer = List.of();
            skipped.clear();
            skipped.putAll(unusable);
            remaining.clear();
            status = read.size() + " blocks loaded. Press 'Place here'.";
        } catch (IOException e) {
            status = "Could not load: " + e.getMessage();
            Config.LOG.warn("Could not load schematic {}", name, e);
        }
    }

    static boolean placed() {
        return origin != null;
    }

    static BlockPos origin() {
        return origin;
    }

    static void placeAt(BlockPos pos) {
        origin = pos;
        attempted.clear();
        Modules.BUILDER.enabled = false;
        survey(Minecraft.getInstance());
        status = "Placed. Check the preview, then switch the module on.";
    }

    static void nudge(int x, int y, int z) {
        if (origin != null) {
            placeAt(origin.offset(x, y, z));
        }
    }

    /** Forget everything, for example on leaving a world. */
    static void reset() {
        stop(Minecraft.getInstance());
        origin = null;
        layer = List.of();
        attempted.clear();
        remaining.clear();
        blocked = 0;
    }

    static void stop(Minecraft client) {
        if (walking) {
            client.options.keyUp.setDown(false);
            client.options.keyJump.setDown(false);
            walking = false;
        }
    }

    private static String reason(Litematic.Cell cell, Block block) {
        if (block == null) {
            return "unknown block";
        }
        Map<String, String> p = cell.properties();
        if (p.containsKey("facing") || p.containsKey("rotation") || p.containsKey("half")
                || p.containsKey("part") || p.containsKey("hinge")) {
            return "needs a facing direction";
        }
        if ("double".equals(p.get("type"))) {
            return "double slab";
        }
        if (!(block.asItem() instanceof BlockItem item) || item.getBlock() != block) {
            return "has no matching item";
        }
        return null;
    }

    private static boolean done(BlockState state, Job job) {
        return state.getBlock() == job.block;
    }

    /** Finds the lowest layer with work left and counts the materials still needed. */
    private static void survey(Minecraft client) {
        remaining.clear();
        blocked = 0;
        List<Job> next = new ArrayList<>();
        int lowest = Integer.MAX_VALUE;
        for (Part part : parts) {
            Litematic.Cell cell = part.cell;
            Job job = new Job(origin.offset(cell.x(), cell.y(), cell.z()), cell, part.block);
            BlockState state = client.level.getBlockState(job.pos);
            if (done(state, job)) {
                continue;
            }
            if (!state.canBeReplaced()) {
                // Something else is there. Leave it and carry on with the rest.
                blocked++;
                continue;
            }
            remaining.merge(cell.id(), 1, Integer::sum);
            if (cell.y() <= lowest) {
                lowest = cell.y();
                next.add(job);
            }
        }
        layer = next;
    }

    static int carried(Minecraft client, String id) {
        int total = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = client.player.getInventory().getItem(slot);
            if (holds(stack, id)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static boolean holds(ItemStack stack, String id) {
        return !stack.isEmpty() && stack.getItem() instanceof BlockItem item
                && BlockEsp.id(item.getBlock()).equals(id);
    }

    /** Puts the item in the selected slot, moving it from the backpack if needed. */
    private static boolean select(Minecraft client, String id) {
        var inventory = client.player.getInventory();
        for (int slot = 0; slot < 9; slot++) {
            if (holds(inventory.getItem(slot), id)) {
                if (inventory.getSelectedSlot() != slot) {
                    inventory.setSelectedSlot(slot);
                    wait = 1;
                    return false;
                }
                return true;
            }
        }
        for (int slot = 9; slot < 36; slot++) {
            if (holds(inventory.getItem(slot), id)) {
                client.gameMode.handleInventoryMouseClick(client.player.inventoryMenu.containerId, slot,
                        inventory.getSelectedSlot(), ClickType.SWAP, client.player);
                wait = 4;
                return false;
            }
        }
        return false;
    }

    /** The neighbouring face to click so that the new block lands at pos. */
    private static BlockHitResult against(Minecraft client, Job job) {
        String axis = job.cell.properties().get("axis");
        String half = job.cell.properties().get("type");
        for (Direction side : Direction.values()) {
            // Logs and pillars take their axis from the face that is clicked.
            if (axis != null && !side.getAxis().getName().equals(axis)) {
                continue;
            }
            if (("bottom".equals(half) && side == Direction.UP) || ("top".equals(half) && side == Direction.DOWN)) {
                continue;
            }
            BlockPos support = job.pos.relative(side);
            BlockState state = client.level.getBlockState(support);
            // Clicking containers or workstations would open them instead of placing.
            if (state.canBeReplaced() || state.getMenuProvider(client.level, support) != null) {
                continue;
            }
            Direction face = side.getOpposite();
            double lift = half == null || side.getAxis() == Direction.Axis.Y ? 0
                    : half.equals("top") ? 0.25 : -0.25;
            Vec3 point = Vec3.atCenterOf(support).add(face.getStepX() * 0.5,
                    face.getStepY() * 0.5 + lift, face.getStepZ() * 0.5);
            return new BlockHitResult(point, face, support, false);
        }
        return null;
    }

    static void tick(Minecraft client) {
        if (!Modules.BUILDER.enabled) {
            stop(client);
            return;
        }
        if (origin == null) {
            status = "Load a schematic and press 'Place here' first.";
            Modules.BUILDER.enabled = false;
            return;
        }
        if (client.screen != null || Freecam.active() || AutoEat.eating()) {
            stop(client);
            return;
        }
        float health = client.player.getHealth();
        if (health < Modules.BUILDER.get("health").integer()) {
            stop(client);
            Modules.BUILDER.enabled = false;
            status = "Stopped: health is low.";
            return;
        }
        if (++sinceSurvey >= 20) {
            sinceSurvey = 0;
            survey(client);
        }
        if (++sinceRetry >= 40) {
            sinceRetry = 0;
            attempted.clear();
        }
        if (wait > 0) {
            wait--;
            return;
        }
        if (remaining.isEmpty()) {
            stop(client);
            Modules.BUILDER.enabled = false;
            status = skipped.isEmpty() && blocked == 0 ? "Finished."
                    : "Finished, apart from skipped or blocked blocks.";
            return;
        }
        Vec3 eye = client.player.getEyePosition(1f);
        double reach = Modules.BUILDER.get("reach").num();
        Job nearest = null;
        double best = Double.MAX_VALUE;
        String missing = null;
        for (Job job : layer) {
            BlockState state = client.level.getBlockState(job.pos);
            if (done(state, job) || !state.canBeReplaced()) {
                continue;
            }
            if (carried(client, job.cell.id()) == 0) {
                missing = job.cell.id();
                continue;
            }
            double distance = Vec3.atCenterOf(job.pos).distanceTo(eye);
            if (distance < best) {
                best = distance;
                nearest = job;
            }
            if (attempted.contains(job.pos) || distance > reach
                    || client.player.getBoundingBox().intersects(new AABB(job.pos))) {
                continue;
            }
            BlockHitResult hit = against(client, job);
            if (hit == null) {
                continue;
            }
            stop(client);
            if (!select(client, job.cell.id())) {
                return;
            }
            client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, hit);
            client.player.swing(InteractionHand.MAIN_HAND);
            attempted.add(job.pos);
            wait = Modules.BUILDER.get("delay").integer();
            status = "Building layer " + (job.cell.y() + 1);
            return;
        }
        if (nearest == null) {
            stop(client);
            status = missing != null ? "Waiting for " + BlockEsp.name(missing)
                    : "Checking the layer...";
            return;
        }
        if (client.player.getBoundingBox().intersects(new AABB(nearest.pos))) {
            stop(client);
            status = "You're standing where a block goes. Step aside.";
        } else if (best <= reach) {
            stop(client);
            status = "Can't place the next block: nothing to place it against.";
        } else if (Modules.BUILDER.get("walk").on()) {
            walk(client, nearest, best);
        } else {
            status = "Move closer to X " + nearest.pos.getX() + " Y " + nearest.pos.getY()
                    + " Z " + nearest.pos.getZ();
        }
    }

    private static void walk(Minecraft client, Job target, double distance) {
        var player = client.player;
        double dx = target.pos.getX() + 0.5 - player.getX(), dz = target.pos.getZ() + 0.5 - player.getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        double moved = Math.abs(player.getX() - lastX) + Math.abs(player.getZ() - lastZ);
        lastX = player.getX();
        lastZ = player.getZ();
        stuck = walking && moved < 0.02 ? stuck + 1 : 0;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        double step = Math.toRadians(yaw);
        BlockPos ahead = BlockPos.containing(player.getX() - Math.sin(step) * 0.8, player.getY() - 0.2,
                player.getZ() + Math.cos(step) * 0.8);
        // Never step where there is nothing solid within two blocks below, or where there is fluid.
        boolean safe = false;
        for (int down = 0; down <= 2 && !safe; down++) {
            BlockState below = client.level.getBlockState(ahead.below(down));
            if (!below.getFluidState().isEmpty()) {
                break;
            }
            safe = !below.canBeReplaced();
        }
        if (flat < 1.5 || stuck > 40 || !safe) {
            stop(client);
            status = "Can't walk there. Move near X " + target.pos.getX() + " Y " + target.pos.getY()
                    + " Z " + target.pos.getZ();
            return;
        }
        walking = true;
        player.setYRot(yaw);
        client.options.keyUp.setDown(true);
        client.options.keyJump.setDown(player.horizontalCollision);
        status = "Walking to the next block (" + Math.round(distance) + "m)";
    }
}
