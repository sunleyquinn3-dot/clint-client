package dev.clint.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Shared drawing helpers and colours. */
final class Ui {
    static final int TEXT = 0xFFE8E9ED;
    static final int MUTED = 0xFF8B8F9A;
    static final int[] PALETTE = {0xFF4FD1C5, 0xFF42A5F5, 0xFF7E57C2, 0xFFEC407A, 0xFFEF5350, 0xFFFF9800,
            0xFFFFEB3B, 0xFF66BB6A, 0xFFFFFFFF, 0xFF9E9E9E};
    private static final Map<String, Float> knobs = new HashMap<>();

    static int accent() {
        return Modules.SETTINGS.get("accent").color();
    }

    static int nextColor(int color) {
        for (int i = 0; i < PALETTE.length; i++) {
            if (PALETTE[i] == color) {
                return PALETTE[(i + 1) % PALETTE.length];
            }
        }
        return PALETTE[0];
    }

    static int width(String text) {
        return Minecraft.getInstance().font.width(text);
    }

    static String fit(String text, int width) {
        if (width(text) <= width) {
            return text;
        }
        return Minecraft.getInstance().font.plainSubstrByWidth(text, Math.max(0, width - 8)) + "..";
    }

    static void text(GuiGraphics g, String text, int x, int y, int color) {
        g.drawString(Minecraft.getInstance().font, text, x, y, color, false);
    }

    static void round(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 1, y, x + w - 1, y + 1, color);
        g.fill(x, y + 1, x + w, y + h - 1, color);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
    }

    static void drawSwitch(GuiGraphics g, String id, int x, int y, boolean on) {
        float target = on ? 1 : 0;
        float at = knobs.getOrDefault(id, target);
        at += (target - at) * 0.3f;
        knobs.put(id, at);
        round(g, x, y, 22, 11, on ? accent() : 0xFF3A3D47);
        int knob = x + 2 + Math.round(at * 11);
        g.fill(knob, y + 2, knob + 7, y + 9, TEXT);
    }
}
