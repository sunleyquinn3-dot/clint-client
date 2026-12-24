package dev.clint.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

final class ClintMenuScreen extends Screen {
    private static final int HEADER = 26;
    private static final int SIDEBAR = 112;
    private static final long FADE_MS = 140;

    // Remembered until the game closes.
    private static int selected;
    private static final double[] scrollTarget = new double[32];

    private double scroll = scrollTarget[selected];
    private long openedAt;
    private long closingAt;
    private int left, top, panelWidth, panelHeight;
    private float scale = 1;

    private String search = "";
    private String focusId;
    private String buffer = "";
    private Consumer<String> onType;
    private Module binding;
    private Row dragging;
    private String tooltip = "";

    ClintMenuScreen() {
        super(Component.literal("Clint Client"));
        openedAt = System.currentTimeMillis();
    }

    boolean isFocused(String id) {
        return id.equals(focusId);
    }

    String buffer() {
        return buffer;
    }

    void focus(String id, String value, Consumer<String> changed) {
        focusId = id;
        buffer = value;
        onType = changed;
    }

    boolean binding(Module module) {
        return binding == module;
    }

    void bind(Module module) {
        binding = module;
    }

    boolean matches(String text) {
        return search.isBlank() || text.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT).trim());
    }

    static String keyName(int key) {
        return key < 0 ? "None" : InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString();
    }

    private void layout() {
        scale = (float) Modules.SETTINGS.get("scale").num();
        // Shrink if the chosen scale would not fit on this window.
        scale = Math.min(scale, Math.min(width / 340f, height / 200f));
        int w = (int) (width / scale), h = (int) (height / scale);
        panelWidth = Math.min(440, w - 12);
        panelHeight = Math.min(290, h - 12);
        left = (w - panelWidth) / 2;
        top = (h - panelHeight) / 2;
    }

    private List<Row> rows() {
        List<Row> rows = Pages.build(this, Modules.ALL.get(selected));
        rows.removeIf(r -> r.search != null && !matches(r.search));
        return rows;
    }

    private int viewX() {
        return left + SIDEBAR + 8;
    }

    private int viewY() {
        return top + HEADER + 6;
    }

    private int viewWidth() {
        return panelWidth - SIDEBAR - 16;
    }

    private int viewHeight() {
        return panelHeight - HEADER - 12;
    }

    private int categoryHeight() {
        return Math.min(20, (panelHeight - HEADER - 8) / Modules.ALL.size());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (minecraft.player == null) {
            return;
        }
        layout();
        long now = System.currentTimeMillis();
        float progress = Math.min(1f, (now - openedAt) / (float) FADE_MS);
        if (closingAt != 0) {
            progress = 1 - Math.min(1f, (now - closingAt) / (float) FADE_MS);
            if (progress <= 0) {
                return;
            }
        }
        float ease = 1 - (1 - progress) * (1 - progress);
        int mx = (int) (mouseX / scale), my = (int) (mouseY / scale);

        g.pose().pushMatrix();
        g.pose().scale(scale, scale);
        float grow = 0.92f + 0.08f * ease;
        g.pose().translate((left + panelWidth / 2f) * (1 - grow), (top + panelHeight / 2f) * (1 - grow));
        g.pose().scale(grow, grow);

        Ui.round(g, left, top, panelWidth, panelHeight, 0xF517181C);
        g.fill(left, top + HEADER, left + SIDEBAR, top + panelHeight - 2, 0xFF1F2127);
        g.fill(left, top + HEADER - 1, left + panelWidth, top + HEADER, Ui.accent());
        Ui.text(g, "Clint Client", left + 8, top + 9, Ui.TEXT);

        int searchX = left + panelWidth - 140;
        Ui.round(g, searchX, top + 5, 132, 15, isFocused("search") ? 0xFF343843 : 0xFF23262D);
        String shown = isFocused("search") ? buffer + "_" : search.isEmpty() ? "Search..." : search;
        Ui.text(g, Ui.fit(shown, 122), searchX + 5, top + 9,
                search.isEmpty() && !isFocused("search") ? Ui.MUTED : Ui.TEXT);

        int ch = categoryHeight();
        for (int i = 0; i < Modules.ALL.size(); i++) {
            Module m = Modules.ALL.get(i);
            int y = top + HEADER + 4 + i * ch;
            boolean hover = mx >= left && mx < left + SIDEBAR && my >= y && my < y + ch;
            if (i == selected || hover) {
                g.fill(left + 3, y, left + SIDEBAR - 3, y + ch, i == selected ? 0xFF2D3039 : 0xFF262931);
            }
            if (i == selected) {
                g.fill(left + 3, y, left + 5, y + ch, Ui.accent());
            }
            Ui.text(g, m.name, left + 10, y + (ch - 8) / 2, i == selected ? Ui.TEXT : Ui.MUTED);
            if (m.toggleable && m.enabled) {
                g.fill(left + SIDEBAR - 9, y + ch / 2 - 1, left + SIDEBAR - 6, y + ch / 2 + 2, Ui.accent());
            }
        }

        List<Row> rows = rows();
        int total = rows.stream().mapToInt(r -> r.height).sum();
        double limit = Math.max(0, total - viewHeight());
        scrollTarget[selected] = Math.max(0, Math.min(limit, scrollTarget[selected]));
        scroll += (scrollTarget[selected] - scroll) * 0.35;
        tooltip = "";
        int vx = viewX(), vy = viewY(), vw = viewWidth(), vh = viewHeight();
        g.enableScissor(vx, vy, vx + vw, vy + vh);
        int y = vy - (int) Math.round(scroll);
        for (Row row : rows) {
            if (y + row.height > vy && y < vy + vh) {
                row.painter.paint(g, vx, y, vw, mx, my);
                if (mx >= vx && mx < vx + vw && my >= y && my < y + row.height && my >= vy && my < vy + vh) {
                    tooltip = row.tip;
                }
            }
            y += row.height;
        }
        g.disableScissor();
        if (limit > 0) {
            int bar = Math.max(12, vh * vh / total);
            int at = vy + (int) ((vh - bar) * (scroll / limit));
            g.fill(vx + vw + 2, at, vx + vw + 4, at + bar, 0xFF4A4E59);
        }
        if (tooltip != null && !tooltip.isEmpty()) {
            int tw = Ui.width(tooltip) + 8;
            int tx = Math.max(2, Math.min(mx + 8, (int) (width / scale) - tw - 2));
            Ui.round(g, tx, my + 10, tw, 14, 0xFF000000);
            Ui.text(g, tooltip, tx + 4, my + 13, Ui.TEXT);
        }
        g.pose().popMatrix();
        super.render(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        layout();
        int mx = (int) (event.x() / scale), my = (int) (event.y() / scale);
        focusId = null;
        binding = null;
        if (my >= top + 5 && my < top + 20 && mx >= left + panelWidth - 140 && mx < left + panelWidth - 8) {
            if (event.button() == 1) {
                search = "";
            }
            focus("search", search, t -> search = t);
            return true;
        }
        int ch = categoryHeight();
        int category = (my - top - HEADER - 4) / ch;
        if (mx >= left && mx < left + SIDEBAR && my >= top + HEADER + 4 && category < Modules.ALL.size()) {
            selected = category;
            search = "";
            scroll = scrollTarget[selected];
            return true;
        }
        int vx = viewX(), vy = viewY();
        if (mx >= vx && mx < vx + viewWidth() && my >= vy && my < vy + viewHeight()) {
            int y = vy - (int) Math.round(scroll);
            for (Row row : rows()) {
                if (my >= y && my < y + row.height) {
                    if (row.click != null && row.click.click(mx - vx, my - y, viewWidth(), event.button())) {
                        dragging = row.drag != null ? row : null;
                    }
                    return true;
                }
                y += row.height;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (dragging != null) {
            dragging.drag.accept((int) (event.x() / scale) - viewX());
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = null;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scrollTarget[selected] -= vertical * 30;
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (binding != null) {
            if (!ClintClient.openKey.matches(event)) {
                binding.key = key == GLFW.GLFW_KEY_ESCAPE ? -1 : key;
                Config.markDirty();
            }
            binding = null;
            return true;
        }
        if (focusId != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) {
                focusId = null;
            } else if (key == GLFW.GLFW_KEY_BACKSPACE && !buffer.isEmpty()) {
                buffer = buffer.substring(0, buffer.length() - 1);
                onType.accept(buffer);
            }
            return true;
        }
        if (ClintClient.openKey.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (focusId == null) {
            return false;
        }
        if (buffer.length() < 120) {
            buffer += event.codepointAsString();
            onType.accept(buffer);
        }
        return true;
    }

    /** Screens are swapped from the tick, never from inside drawing. */
    @Override
    public void tick() {
        if (minecraft.player == null || (closingAt != 0 && System.currentTimeMillis() - closingAt >= FADE_MS)) {
            minecraft.setScreen(null);
        }
    }

    @Override
    public void onClose() {
        if (closingAt == 0) {
            closingAt = System.currentTimeMillis();
        }
    }

    @Override
    public void removed() {
        Config.saveIfDirty();
        Store.saveIfDirty();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
