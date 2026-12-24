package dev.clint.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;

/** Uses only the player entities the game already has loaded. Nothing is cached after they leave. */
final class Radar {
    static UUID selected;
    private static final Set<UUID> present = new HashSet<>();

    static void clear() {
        present.clear();
        selected = null;
    }

    static List<AbstractClientPlayer> players(Minecraft client) {
        double radius = Modules.RADAR.get("radius").num();
        List<AbstractClientPlayer> out = new ArrayList<>();
        for (AbstractClientPlayer player : client.level.players()) {
            if (player != client.player && !player.isRemoved() && player.distanceTo(client.player) <= radius) {
                out.add(player);
            }
        }
        out.sort(Comparator.comparingDouble(p -> p.distanceToSqr(client.player)));
        return out;
    }

    static boolean isFriend(String name) {
        return Store.data.friends.stream().anyMatch(f -> f.equalsIgnoreCase(name));
    }

    static void toggleFriend(String name) {
        if (!Store.data.friends.removeIf(f -> f.equalsIgnoreCase(name))) {
            Store.data.friends.add(name);
        }
        Store.markDirty();
    }

    static String direction(double dx, double dz) {
        String[] names = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        double angle = Math.toDegrees(Math.atan2(-dx, dz));
        return names[Math.floorMod((int) Math.round(angle / 45.0), 8)];
    }

    static void tick(Minecraft client) {
        if (!Modules.RADAR.enabled) {
            present.clear();
            return;
        }
        Set<UUID> now = new HashSet<>();
        for (AbstractClientPlayer player : players(client)) {
            now.add(player.getUUID());
            if (!present.contains(player.getUUID()) && Modules.RADAR.get("notify").on()) {
                String name = player.getName().getString();
                Notify.send("radar", "Player in range", name,
                        Math.round(player.distanceTo(client.player)) + " blocks away", 0xFF42A5F5);
            }
        }
        present.clear();
        present.addAll(now);
    }
}
