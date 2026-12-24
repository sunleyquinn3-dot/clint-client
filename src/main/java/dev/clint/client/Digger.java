package dev.clint.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Digs out the box between two corners, top layer first. It aims and holds the attack key, so
 * blocks break the ordinary way, and it only attacks a block the crosshair shows inside the box.
 */
final class Digger {
    private static final int MAX_VOLUME = 100_000;

    static String status = "Set both corners.";
    static String first = "", second = "";
    static int left, protectedBlocks;
    private static List<BlockPos> layer = List.of();
    /** Targets that could not be reached or seen, with the tick at which to try again. */
    private static final Map<BlockPos, Integer> ignored = new HashMap<>();
    private static BlockPos target;
    private static int clock, aimTicks;
    private static boolean attacking;

    static BlockPos parse(String text) {
        String[] parts = text.trim().split("[,\\s]+");
        if (parts.length != 3) {
            return null;
        }
        try {
            return new BlockPos((int) Math.floor(Double.parseDouble(parts[0])),
                    (int) Math.floor(Double.parseDouble(parts[1])),
                    (int) Math.floor(Double.parseDouble(parts[2])));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static String text(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    /** Lowest and highest corner, or null if the corners are missing or the box is too big. */
    static BlockPos[] bounds() {
        BlockPos a = parse(first), b = parse(second);
        if (a == null || b == null) {
            return null;
        }
        BlockPos min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()),
                Math.min(a.getZ(), b.getZ()));
        BlockPos max = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()),
                Math.max(a.getZ(), b.getZ()));
        long volume = (max.getX() - min.getX() + 1L) * (max.getY() - min.getY() + 1L)
                * (max.getZ() - min.getZ() + 1L);
        return volume > MAX_VOLUME ? null : new BlockPos[] {min, max};
    }

    static void changed() {
        Modules.DIGGER.enabled = false;
        layer = List.of();
        ignored.clear();
        target = null;
        left = 0;
        protectedBlocks = 0;
        status = parse(first) == null || parse(second) == null ? "Set both corners."
                : bounds() == null ? "Too big. The limit is " + MAX_VOLUME + " blocks."
                : "Ready. Switch the module on and close the menu.";
    }

    static void reset() {
        stop(Minecraft.getInstance());
        first = "";
        second = "";
        changed();
    }

    static void stop(Minecraft client) {
        release(client);
        Walker.stop(client);
    }

    private static void release(Minecraft client) {
        if (attacking) {
            client.options.keyAttack.setDown(false);
            attacking = false;
        }
    }

    private static void halt(Minecraft client, String why) {
        stop(client);
        Modules.DIGGER.enabled = false;
        status = why;
    }

    private static boolean inside(BlockPos[] box, BlockPos p) {
        return p.getX() >= box[0].getX() && p.getX() <= box[1].getX() && p.getY() >= box[0].getY()
                && p.getY() <= box[1].getY() && p.getZ() >= box[0].getZ() && p.getZ() <= box[1].getZ();
    }

    /** Anything that is left alone: bedrock, containers, spawners and blocks holding back fluid. */
    private static boolean keep(Minecraft client, BlockPos pos, BlockState state) {
        if (state.getDestroySpeed(client.level, pos) < 0 || state.hasBlockEntity()
                || !state.getFluidState().isEmpty()) {
            return true;
        }
        for (Direction side : Direction.values()) {
            if (!client.level.getBlockState(pos.relative(side)).getFluidState().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static boolean solid(Minecraft client, BlockPos pos) {
        BlockState state = client.level.getBlockState(pos);
        return !state.isAir() && state.getFluidState().isEmpty();
    }

    /** Whether breaking this would drop the player into a hole or fluid. */
    private static boolean unsafeFooting(Minecraft client, BlockPos pos) {
        var box = client.player.getBoundingBox();
        boolean under = pos.getY() < client.player.getY() && pos.getY() >= client.player.getY() - 1.5
                && box.maxX > pos.getX() && box.minX < pos.getX() + 1
                && box.maxZ > pos.getZ() && box.minZ < pos.getZ() + 1;
        return under && !solid(client, pos.below(1)) && !solid(client, pos.below(2));
    }

    private static void survey(Minecraft client, BlockPos[] box) {
        List<BlockPos> next = new ArrayList<>();
        left = 0;
        protectedBlocks = 0;
        int top = Integer.MIN_VALUE;
        for (int y = box[1].getY(); y >= box[0].getY(); y--) {
            for (int x = box[0].getX(); x <= box[1].getX(); x++) {
                for (int z = box[0].getZ(); z <= box[1].getZ(); z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = client.level.getBlockState(pos);
                    if (state.isAir()) {
                        continue;
                    }
                    if (keep(client, pos, state)) {
                        protectedBlocks++;
                        continue;
                    }
                    left++;
                    if (y >= top) {
                        top = y;
                        next.add(pos);
                    }
                }
            }
        }
        layer = next;
    }

    /** Selects the fastest usable tool. Returns false if none would collect the block. */
    private static boolean tool(Minecraft client, BlockState state) {
        var inventory = client.player.getInventory();
        int best = -1;
        float speed = 0;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inventory.getItem(slot);
            // Keep tools from breaking completely.
            if (stack.isDamageableItem() && stack.getMaxDamage() - stack.getDamageValue() <= 10) {
                continue;
            }
            if (state.requiresCorrectToolForDrops() && !stack.isCorrectToolForDrops(state)) {
                continue;
            }
            float s = stack.getDestroySpeed(state);
            if (s > speed || s == speed && slot == inventory.getSelectedSlot()) {
                speed = s;
                best = slot;
            }
        }
        if (best < 0) {
            return false;
        }
        inventory.setSelectedSlot(best);
        return true;
    }

    private static void aim(Minecraft client, BlockPos pos) {
        Vec3 eye = client.player.getEyePosition(1f);
        Vec3 point = Vec3.atCenterOf(pos);
        double dx = point.x - eye.x, dy = point.y - eye.y, dz = point.z - eye.z;
        client.player.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
        client.player.setXRot((float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
    }

    static void tick(Minecraft client) {
        if (!Modules.DIGGER.enabled) {
            release(client);
            if (!Modules.BUILDER.enabled) {
                Walker.stop(client);
            }
            return;
        }
        Modules.BUILDER.enabled = false;
        BlockPos[] box = bounds();
        if (box == null) {
            halt(client, "Set both corners first (limit " + MAX_VOLUME + " blocks).");
            return;
        }
        if (client.screen != null || Freecam.active() || AutoEat.eating()) {
            stop(client);
            return;
        }
        if (client.player.getHealth() < Modules.DIGGER.get("health").integer()) {
            halt(client, "Stopped: health is low.");
            return;
        }
        if (Modules.DIGGER.get("full").on() && client.player.getInventory().getFreeSlot() < 0) {
            halt(client, "Stopped: inventory is full.");
            return;
        }
        if (++clock % 20 == 1 || layer.isEmpty()) {
            survey(client, box);
        }
        if (left == 0) {
            halt(client, protectedBlocks == 0 ? "Finished."
                    : "Finished. Left " + protectedBlocks + " protected blocks.");
            return;
        }
        ignored.values().removeIf(until -> until <= clock);
        double reach = Modules.DIGGER.get("reach").num();
        Vec3 eye = client.player.getEyePosition(1f);
        if (target == null || client.level.getBlockState(target).isAir() || !layer.contains(target)
                || ignored.containsKey(target)) {
            release(client);
            target = null;
            aimTicks = 0;
            double best = Double.MAX_VALUE;
            for (BlockPos pos : layer) {
                if (ignored.containsKey(pos) || client.level.getBlockState(pos).isAir()
                        || unsafeFooting(client, pos)) {
                    continue;
                }
                // The block being stood on goes last.
                double d = Vec3.atCenterOf(pos).distanceTo(eye)
                        + (pos.getY() < client.player.getY() && pos.equals(client.player.blockPosition().below(1)) ? 10 : 0);
                if (d < best) {
                    best = d;
                    target = pos;
                }
            }
            if (target == null) {
                stop(client);
                status = "Nothing I can safely reach right now.";
                return;
            }
        }
        if (Vec3.atCenterOf(target).distanceTo(eye) > reach) {
            release(client);
            if (Walker.towards(client, target)) {
                status = "Walking. " + left + " blocks left.";
            } else {
                ignored.put(target, clock + 100);
                status = "Can't walk to " + text(target) + ", trying another block.";
            }
            return;
        }
        Walker.stop(client);
        aim(client, target);
        // The crosshair updates on the next tick. Only attack what it shows, if that is allowed.
        if (client.hitResult instanceof BlockHitResult hit && inside(box, hit.getBlockPos())) {
            BlockPos pos = hit.getBlockPos();
            BlockState state = client.level.getBlockState(pos);
            if (!state.isAir() && !keep(client, pos, state) && !unsafeFooting(client, pos)) {
                if (!tool(client, state)) {
                    halt(client, "Stopped: need a suitable tool in the hotbar for "
                            + BlockEsp.name(BlockEsp.id(state.getBlock())) + ".");
                    return;
                }
                client.options.keyAttack.setDown(true);
                attacking = true;
                aimTicks = 0;
                status = "Digging. " + left + " blocks left.";
                return;
            }
        }
        release(client);
        if (++aimTicks > 10) {
            ignored.put(target, clock + 100);
        }
    }
}
