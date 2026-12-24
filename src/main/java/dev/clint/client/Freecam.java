package dev.clint.client;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** A detached camera. The player entity is not moved and receives no movement input. */
public final class Freecam {
    private static Vec3 position = Vec3.ZERO;
    private static Vec3 smoothed = Vec3.ZERO;
    private static float yaw, pitch, health;
    private static long last;
    private static CameraType previous;

    public static boolean active() {
        return Modules.FREECAM.enabled;
    }

    public static Vec3 position() {
        return smoothed;
    }

    public static float yaw() {
        return yaw;
    }

    public static float pitch() {
        return pitch;
    }

    static Vec3 look() {
        return Vec3.directionFromRotation(pitch, yaw);
    }

    static void set(boolean on) {
        Minecraft client = Minecraft.getInstance();
        if (on == Modules.FREECAM.enabled) {
            return;
        }
        if (on) {
            if (client.player == null) {
                return;
            }
            position = smoothed = client.player.getEyePosition(1f);
            yaw = client.player.getYRot();
            pitch = client.player.getXRot();
            health = client.player.getHealth();
            previous = client.options.getCameraType();
            // Third person renders the player body and hides the held item.
            client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            last = System.nanoTime();
        } else if (previous != null) {
            client.options.setCameraType(previous);
            previous = null;
        }
        Modules.FREECAM.enabled = on;
    }

    /** Mouse movement, in the same units as Entity.turn. */
    public static void turn(double dx, double dy) {
        yaw += (float) dx * 0.15f;
        pitch = Math.max(-90f, Math.min(90f, pitch + (float) dy * 0.15f));
    }

    /** Called every frame while the camera is set up. */
    public static void move() {
        Minecraft client = Minecraft.getInstance();
        long now = System.nanoTime();
        double seconds = Math.min(0.1, (now - last) / 1e9);
        last = now;
        Module m = Modules.FREECAM;
        if (client.screen == null && client.player != null) {
            var keys = client.options;
            double forward = (keys.keyUp.isDown() ? 1 : 0) - (keys.keyDown.isDown() ? 1 : 0);
            double side = (keys.keyLeft.isDown() ? 1 : 0) - (keys.keyRight.isDown() ? 1 : 0);
            double up = (keys.keyJump.isDown() ? 1 : 0) - (keys.keyShift.isDown() ? 1 : 0);
            double radians = Math.toRadians(yaw);
            Vec3 ahead = new Vec3(-Math.sin(radians), 0, Math.cos(radians));
            Vec3 left = new Vec3(Math.cos(radians), 0, Math.sin(radians));
            Vec3 motion = ahead.scale(forward).add(left.scale(side)).add(0, up, 0);
            if (motion.lengthSqr() > 0) {
                double speed = m.get(keys.keySprint.isDown() ? "sprint" : "speed").num();
                position = position.add(motion.normalize().scale(speed * seconds));
            }
            Vec3 home = client.player.getEyePosition(1f);
            Vec3 offset = position.subtract(home);
            double limit = m.get("limit").num();
            if (offset.length() > limit) {
                position = home.add(offset.normalize().scale(limit));
            }
        }
        double smooth = m.get("smooth").num();
        double blend = smooth <= 0 ? 1 : 1 - Math.pow(smooth, seconds * 30);
        smoothed = smoothed.add(position.subtract(smoothed).scale(blend));
    }

    static void tick(Minecraft client) {
        if (!active()) {
            return;
        }
        float current = client.player.getHealth();
        if (!client.player.isAlive() || (Modules.FREECAM.get("damage").on() && current < health)) {
            set(false);
        }
        health = current;
    }
}
