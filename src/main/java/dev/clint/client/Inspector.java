package dev.clint.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CrafterMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The crosshair tooltip, plus memory of containers the player has actually opened. */
final class Inspector {
    private record Fill(int used, int total) {
    }

    private static final Map<BlockPos, Fill> opened = new HashMap<>();
    private static BlockPos lookedAt;
    private static int openTicks;

    static void clear() {
        opened.clear();
        lookedAt = null;
    }

    /** Records slot use only for containers the server has shown to the player. */
    static void tick(Minecraft client) {
        if (client.screen instanceof AbstractContainerScreen<?> screen) {
            AbstractContainerMenu menu = screen.getMenu();
            boolean container = menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu
                    || menu instanceof HopperMenu || menu instanceof DispenserMenu
                    || menu instanceof AbstractFurnaceMenu || menu instanceof CrafterMenu;
            // Wait a moment so the server has had time to send the contents.
            if (container && lookedAt != null && ++openTicks > 10) {
                int used = 0, total = 0;
                for (Slot slot : menu.slots) {
                    if (slot.container != client.player.getInventory()) {
                        total++;
                        used += slot.hasItem() ? 1 : 0;
                    }
                }
                if (total > 0) {
                    opened.put(lookedAt, new Fill(used, total));
                }
            }
            return;
        }
        openTicks = 0;
        if (client.screen == null) {
            lookedAt = client.hitResult instanceof BlockHitResult hit ? hit.getBlockPos() : null;
        }
    }

    private static boolean isStorage(String id) {
        return BlockEsp.STASH.stream().anyMatch(p -> p.id.equals(id));
    }

    private static int capacity(String id) {
        String name = id.substring(id.indexOf(':') + 1);
        if (name.endsWith("shulker_box") || name.equals("chest") || name.equals("trapped_chest")
                || name.equals("barrel") || name.equals("ender_chest")) {
            return 27;
        }
        return switch (name) {
            case "dispenser", "dropper", "crafter" -> 9;
            case "hopper" -> 5;
            case "furnace", "blast_furnace", "smoker" -> 3;
            default -> 0;
        };
    }

    static List<String> block(Minecraft client, BlockPos pos) {
        String id = BlockEsp.id(client.level.getBlockState(pos).getBlock());
        List<String> lines = new ArrayList<>();
        lines.add(BlockEsp.name(id));
        lines.add(isStorage(id) ? "Storage block" : "Block");
        lines.add("X " + pos.getX() + "  Y " + pos.getY() + "  Z " + pos.getZ());
        lines.add("Distance: " + Math.round(Math.sqrt(pos.distSqr(client.player.blockPosition()))) + " blocks");
        if (isStorage(id)) {
            Fill fill = opened.get(pos);
            if (fill == null) {
                lines.add("Capacity: " + capacity(id) + " slots (double chests hold 54)");
                lines.add("Fullness: Unknown");
            } else {
                lines.add("Storage: " + fill.used + "/" + fill.total + " slots when last opened");
                lines.add("Fullness: " + Math.round(100.0 * fill.used / fill.total) + "%");
            }
        }
        Finders.ChunkResult chunk = Finders.chunkResults.get(
                net.minecraft.world.level.ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
        lines.add("Confidence: " + (chunk == null ? "Not assessed" : chunk.confidence().label));
        return lines;
    }

    static List<String> group(Minecraft client, Finders.Group group) {
        List<String> lines = new ArrayList<>();
        lines.add(group.category() + " group (" + group.members().size() + ")");
        lines.add("Confidence: " + group.confidence().label);
        group.counts().entrySet().stream().limit(6)
                .forEach(e -> lines.add(e.getValue() + " x " + BlockEsp.name(e.getKey())));
        lines.add("Distance: " + Math.round(Math.sqrt(group.center().distSqr(client.player.blockPosition()))));
        return lines;
    }

    static List<String> chunk(Minecraft client, Finders.ChunkResult chunk) {
        List<String> lines = new ArrayList<>();
        lines.add("Chunk " + chunk.x + ", " + chunk.z);
        lines.add("Confidence: " + chunk.confidence().label + (chunk.marked() ? " (marked)" : ""));
        chunk.reasons.stream().limit(6).forEach(lines::add);
        double dx = chunk.x * 16 + 8 - client.player.getX(), dz = chunk.z * 16 + 8 - client.player.getZ();
        lines.add("Distance: " + Math.round(Math.sqrt(dx * dx + dz * dz)) + " blocks");
        lines.add("First seen: " + Notify.time(chunk.first));
        return lines;
    }

    /** Draws the tooltip for whatever highlight the crosshair ray hits first. */
    static void render(Minecraft client, GuiGraphics graphics) {
        if (!Modules.SETTINGS.get("tooltips").on() || client.screen != null || Draw.targets.isEmpty()) {
            return;
        }
        boolean freecam = Modules.FREECAM.enabled;
        Vec3 from = freecam ? Freecam.position() : client.player.getEyePosition(1f);
        Vec3 to = from.add((freecam ? Freecam.look() : client.player.getViewVector(1f)).scale(512));
        Draw.Target best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Draw.Target target : Draw.targets) {
            // Skip boxes the viewer is standing inside, such as the current chunk.
            if (target.box().contains(from)) {
                continue;
            }
            var hit = target.box().clip(from, to);
            if (hit.isEmpty()) {
                continue;
            }
            double distance = hit.get().distanceToSqr(from);
            if (best == null || target.priority() < best.priority()
                    || (target.priority() == best.priority() && distance < bestDistance)) {
                best = target;
                bestDistance = distance;
            }
        }
        if (best == null) {
            return;
        }
        List<String> lines = best.lines().get();
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, client.font.width(line));
        }
        int x = Math.min(graphics.guiWidth() / 2 + 12, graphics.guiWidth() - width - 12);
        int y = Math.min(graphics.guiHeight() / 2 + 12, graphics.guiHeight() - lines.size() * 10 - 10);
        graphics.fill(x, y, x + width + 10, y + lines.size() * 10 + 6, 0xE617181C);
        graphics.fill(x, y, x + 2, y + lines.size() * 10 + 6, Modules.SETTINGS.get("accent").color());
        for (int i = 0; i < lines.size(); i++) {
            graphics.drawString(client.font, lines.get(i), x + 7, y + 4 + i * 10,
                    i == 0 ? 0xFFFFFFFF : 0xFFB8BCC6, false);
        }
    }
}
