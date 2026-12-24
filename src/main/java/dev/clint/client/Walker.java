package dev.clint.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Walks in a straight line over safe ground, jumping up single blocks. No pathfinding. */
final class Walker {
    private static boolean walking;
    private static int stuck;
    private static double lastX, lastZ;

    static void stop(Minecraft client) {
        if (walking) {
            client.options.keyUp.setDown(false);
            client.options.keyJump.setDown(false);
            walking = false;
        }
        stuck = 0;
    }

    /** One tick towards the block. Returns false if it can't get any closer. */
    static boolean towards(Minecraft client, BlockPos target) {
        var player = client.player;
        double dx = target.getX() + 0.5 - player.getX(), dz = target.getZ() + 0.5 - player.getZ();
        double moved = Math.abs(player.getX() - lastX) + Math.abs(player.getZ() - lastZ);
        lastX = player.getX();
        lastZ = player.getZ();
        stuck = walking && moved < 0.02 ? stuck + 1 : 0;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        double step = Math.toRadians(yaw);
        BlockPos ahead = BlockPos.containing(player.getX() - Math.sin(step) * 0.8, player.getY() - 0.2,
                player.getZ() + Math.cos(step) * 0.8);
        // Never step into fluid, or where there is nothing solid within two blocks below.
        boolean safe = false;
        if (client.level.getBlockState(ahead.above(1)).getFluidState().isEmpty()) {
            for (int down = 0; down <= 2 && !safe; down++) {
                BlockState below = client.level.getBlockState(ahead.below(down));
                if (!below.getFluidState().isEmpty()) {
                    break;
                }
                safe = !below.canBeReplaced();
            }
        }
        if (Math.sqrt(dx * dx + dz * dz) < 0.8 || stuck > 40 || !safe) {
            stop(client);
            return false;
        }
        walking = true;
        player.setYRot(yaw);
        client.options.keyUp.setDown(true);
        client.options.keyJump.setDown(player.horizontalCollision);
        return true;
    }
}
