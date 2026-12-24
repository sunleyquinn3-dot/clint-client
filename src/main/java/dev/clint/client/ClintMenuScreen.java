package dev.clint.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

final class ClintMenuScreen extends Screen {
    private static final String[] CATEGORIES = {
            "Base Finder", "Block ESP", "Suspicious Chunks", "Stash Finder",
            "Amethyst Finder", "Plant Finder", "Player Radar", "Freecam",
            "Discoveries", "Waypoints", "Performance", "Settings"
    };

    private static final int BACKGROUND = 0x17181C;
    private static final int SIDEBAR = 0x1F2127;
    private static final int ACCENT = 0x4FD1C5;
    private static final int TEXT = 0xE8E9ED;
    private static final int MUTED = 0x8B8F9A;
    private static final int HEADER = 28;
    private static final int SIDEBAR_WIDTH = 120;
    private static final int RADIUS = 6;
    private static final long FADE_MS = 150;

    // Remembered until the game closes.
    private static int selected;

    private final KeyMapping openKey;
    private long openedAt;
    private int left, top, panelWidth, panelHeight, rowHeight;

    ClintMenuScreen(KeyMapping openKey) {
        super(Component.literal("Clint Client"));
        this.openKey = openKey;
        this.openedAt = Util.getMillis();
    }

    @Override
    protected void init() {
        panelWidth = Math.min(380, width - 16);
        panelHeight = Math.min(240, height - 16);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        rowHeight = Math.max(10, (panelHeight - HEADER - 8) / CATEGORIES.length);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        float fade = Math.min(1f, (Util.getMillis() - openedAt) / (float) FADE_MS);

        roundedRect(graphics, left, top, panelWidth, panelHeight, color(BACKGROUND, fade));
        graphics.fill(left, top + HEADER, left + SIDEBAR_WIDTH, top + panelHeight - RADIUS,
                color(SIDEBAR, fade));
        graphics.fill(left, top + HEADER - 1, left + panelWidth, top + HEADER, color(ACCENT, fade));
        graphics.drawString(font, title, left + 10, top + 10, color(TEXT, fade), false);

        for (int i = 0; i < CATEGORIES.length; i++) {
            int y = rowY(i);
            boolean hovered = rowAt(mouseX, mouseY) == i;
            if (i == selected || hovered) {
                graphics.fill(left + 4, y, left + SIDEBAR_WIDTH - 4, y + rowHeight,
                        color(i == selected ? 0x2D3039 : 0x262931, fade));
            }
            if (i == selected) {
                graphics.fill(left + 4, y, left + 6, y + rowHeight, color(ACCENT, fade));
            }
            graphics.drawString(font, CATEGORIES[i], left + 12, y + (rowHeight - 8) / 2,
                    color(i == selected ? TEXT : MUTED, fade), false);
        }

        int contentX = left + SIDEBAR_WIDTH + 14;
        graphics.drawString(font, CATEGORIES[selected], contentX, top + HEADER + 12,
                color(TEXT, fade), false);
        graphics.drawString(font, "Not added yet", contentX, top + HEADER + 28,
                color(MUTED, fade), false);

        super.render(graphics, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int row = rowAt(event.x(), event.y());
        if (event.button() == 0 && row >= 0) {
            selected = row;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (openKey.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int rowY(int index) {
        return top + HEADER + 4 + index * rowHeight;
    }

    private int rowAt(double x, double y) {
        if (x < left + 4 || x >= left + SIDEBAR_WIDTH - 4) {
            return -1;
        }
        for (int i = 0; i < CATEGORIES.length; i++) {
            if (y >= rowY(i) && y < rowY(i) + rowHeight) {
                return i;
            }
        }
        return -1;
    }

    private static int color(int rgb, float alpha) {
        // Text with near-zero alpha is treated as opaque or skipped, so keep a small floor.
        return (Math.max(8, (int) (alpha * 255)) << 24) | rgb;
    }

    private static void roundedRect(GuiGraphics graphics, int x, int y, int w, int h, int argb) {
        graphics.fill(x, y + RADIUS, x + w, y + h - RADIUS, argb);
        for (int row = 0; row < RADIUS; row++) {
            double dy = RADIUS - row - 0.5;
            int inset = RADIUS - (int) Math.round(Math.sqrt(RADIUS * RADIUS - dy * dy));
            graphics.fill(x + inset, y + row, x + w - inset, y + row + 1, argb);
            graphics.fill(x + inset, y + h - row - 1, x + w - inset, y + h - row, argb);
        }
    }
}
