package dev.clint.client;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** Temporary toasts, optional chat lines and sounds. */
final class Notify {
    private static final class Toast {
        final String group, title, detail, coords;
        final int color;
        long shown;
        int count = 1;

        Toast(String group, String title, String detail, String coords, int color) {
            this.group = group;
            this.title = title;
            this.detail = detail;
            this.coords = coords;
            this.color = color;
        }
    }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("d MMM HH:mm");
    private static final List<Toast> toasts = new ArrayList<>();
    private static final Map<String, Long> lastByGroup = new HashMap<>();
    private static final java.util.Set<String> seen = new java.util.HashSet<>();

    static String time(long millis) {
        return TIME.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()));
    }

    static void clear() {
        toasts.clear();
        seen.clear();
        lastByGroup.clear();
    }

    static void discovery(String toggle, String title, Confidence level, String detail, String coords,
                          String dedupe) {
        Module s = Modules.SETTINGS;
        if (!s.get(toggle).on() || !seen.add(dedupe)) {
            return;
        }
        for (Confidence c : Confidence.values()) {
            if (c.label.equals(s.get("n_min").text()) && level.ordinal() < c.ordinal()) {
                return;
            }
        }
        send(toggle, title, detail + " | " + level.label, coords, level.color);
    }

    static void send(String group, String title, String detail, String coords, int color) {
        Module s = Modules.SETTINGS;
        Minecraft client = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        boolean cooling = now - lastByGroup.getOrDefault(group, 0L) < s.get("n_cooldown").integer() * 1000L;
        if (cooling) {
            // Repeats during the cooldown are folded into the toast already on screen.
            for (Toast toast : toasts) {
                if (toast.group.equals(group)) {
                    toast.count++;
                    return;
                }
            }
        }
        lastByGroup.put(group, now);
        if (s.get("toasts").on()) {
            toasts.add(new Toast(group, title, detail, coords, color));
            while (toasts.size() > 40) {
                toasts.remove(0);
            }
        }
        if (s.get("chat").on() && !cooling) {
            client.gui.getChat().addMessage(Component.literal("[Clint] " + title + ": " + detail + " (" + coords + ")"));
        }
        if (s.get("sound").on() && !cooling) {
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2f));
        }
    }

    static void render(Minecraft client, GuiGraphics graphics) {
        Module s = Modules.SETTINGS;
        long now = System.currentTimeMillis();
        long life = s.get("n_time").integer() * 1000L;
        toasts.removeIf(t -> t.shown != 0 && now - t.shown > life);
        String position = s.get("n_pos").text();
        boolean right = position.endsWith("right"), bottom = position.startsWith("Bottom");
        int max = s.get("n_max").integer();
        for (int i = 0; i < Math.min(max, toasts.size()); i++) {
            Toast toast = toasts.get(i);
            if (toast.shown == 0) {
                toast.shown = now;
            }
            long age = now - toast.shown;
            float slide = Math.min(1f, Math.min(age, life - age) / 200f);
            String title = toast.count > 1 ? toast.title + " (x" + toast.count + ")" : toast.title;
            int width = Math.max(150, Math.max(client.font.width(title),
                    Math.max(client.font.width(toast.detail), client.font.width(toast.coords))) + 16);
            int hidden = (int) ((1 - Math.max(0, slide)) * (width + 6));
            int x = right ? graphics.guiWidth() - width - 6 + hidden : 6 - hidden;
            int y = bottom ? graphics.guiHeight() - (i + 1) * 40 - 6 : 6 + i * 40;
            graphics.fill(x, y, x + width, y + 36, 0xF017181C);
            graphics.fill(x, y, x + 3, y + 36, toast.color);
            graphics.drawString(client.font, title, x + 9, y + 4, 0xFFFFFFFF, false);
            graphics.drawString(client.font, toast.detail, x + 9, y + 15, toast.color, false);
            graphics.drawString(client.font, toast.coords, x + 9, y + 25, 0xFF8B8F9A, false);
        }
    }
}
