package dev.clint.client;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** The building blocks of every menu page. */
final class Row {
    interface Painter {
        void paint(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY);
    }

    interface Click {
        boolean click(int localX, int localY, int w, int button);
    }

    final int height;
    final Painter painter;
    Click click;
    /** Called while the mouse is dragged after pressing this row. */
    Consumer<Integer> drag;
    String dragId;
    String tip = "";
    /** Text the search bar matches. Null rows are always shown. */
    String search;

    Row(int height, Painter painter) {
        this.height = height;
        this.painter = painter;
    }

    Row tip(String text) {
        tip = text;
        return this;
    }

    Row search(String text) {
        search = text;
        return this;
    }

    Row onClick(Runnable action) {
        click = (x, y, w, button) -> {
            action.run();
            return true;
        };
        return this;
    }

    record Button(String label, int color, Runnable action) {
    }

    static Button button(String label, Runnable action) {
        return new Button(label, Ui.TEXT, action);
    }

    static Row text(String text, int color) {
        return new Row(12, (g, x, y, w, mx, my) -> Ui.text(g, Ui.fit(text, w - 4), x + 2, y + 2, color));
    }

    static Row heading(String text) {
        return new Row(18, (g, x, y, w, mx, my) -> {
            Ui.text(g, text, x + 2, y + 7, Ui.accent());
            g.fill(x, y + 16, x + w, y + 17, 0xFF2D3039);
        });
    }

    static Row buttons(Button... buttons) {
        Row row = new Row(18, (g, x, y, w, mx, my) -> {
            int bx = x;
            for (Button b : buttons) {
                int bw = Ui.width(b.label) + 12;
                boolean hover = mx >= bx && mx < bx + bw && my >= y && my < y + 16;
                Ui.round(g, bx, y + 1, bw, 14, hover ? 0xFF3A3E49 : 0xFF2A2D35);
                Ui.text(g, b.label, bx + 6, y + 4, b.color);
                bx += bw + 4;
            }
        });
        row.click = (lx, ly, w, button) -> {
            int bx = 0;
            for (Button b : buttons) {
                int bw = Ui.width(b.label) + 12;
                if (lx >= bx && lx < bx + bw) {
                    b.action.run();
                    return true;
                }
                bx += bw + 4;
            }
            return false;
        };
        return row;
    }

    static Row toggle(String id, String label, int labelColor, BooleanSupplier value, Runnable flip) {
        return new Row(18, (g, x, y, w, mx, my) -> {
            Ui.text(g, Ui.fit(label, w - 40), x + 2, y + 5, labelColor);
            Ui.drawSwitch(g, id, x + w - 26, y + 3, value.getAsBoolean());
        }).onClick(flip).search(label);
    }

    /** A clickable list line with a right-aligned value. */
    static Row entry(String label, int labelColor, String value, Runnable action) {
        return new Row(16, (g, x, y, w, mx, my) -> {
            boolean hover = mx >= x && mx < x + w && my >= y && my < y + 15;
            Ui.round(g, x, y, w, 15, hover ? 0xFF2D3039 : 0xFF23262D);
            int vw = Ui.width(value);
            Ui.text(g, Ui.fit(label, w - vw - 16), x + 5, y + 4, labelColor);
            Ui.text(g, value, x + w - vw - 5, y + 4, Ui.MUTED);
        }).onClick(action).search(label + " " + value);
    }

    static Row number(Setting s, Runnable changed) {
        Row row = new Row(22, (g, x, y, w, mx, my) -> {
            Ui.text(g, s.name, x + 2, y + 3, Ui.TEXT);
            String value = s.display();
            Ui.text(g, value, x + w - Ui.width(value) - 2, y + 3, Ui.accent());
            double t = (s.num() - s.min) / (s.max - s.min);
            g.fill(x + 2, y + 15, x + w - 2, y + 18, 0xFF3A3D47);
            int end = x + 2 + (int) ((w - 4) * t);
            g.fill(x + 2, y + 15, end, y + 18, Ui.accent());
            g.fill(end - 2, y + 13, end + 2, y + 20, Ui.TEXT);
        });
        int[] width = {1};
        row.drag = lx -> {
            double t = Mth.clamp((lx - 2) / (double) Math.max(1, width[0] - 4), 0, 1);
            s.set(s.min + t * (s.max - s.min));
            changed.run();
        };
        row.dragId = s.id;
        row.click = (lx, ly, w, button) -> {
            width[0] = w;
            row.drag.accept(lx);
            return true;
        };
        row.tip = s.help;
        row.search = s.name;
        return row;
    }

    static Row choice(Setting s, Runnable changed) {
        Row row = new Row(18, (g, x, y, w, mx, my) -> {
            Ui.text(g, s.name, x + 2, y + 5, Ui.TEXT);
            String value = "< " + s.text() + " >";
            Ui.text(g, value, x + w - Ui.width(value) - 2, y + 5, Ui.accent());
        });
        row.click = (lx, ly, w, button) -> {
            int i = s.choices.indexOf(s.text()) + (button == 1 ? -1 : 1);
            s.set(s.choices.get(Math.floorMod(i, s.choices.size())));
            changed.run();
            return true;
        };
        row.tip = s.help;
        row.search = s.name;
        return row;
    }

    /** A text box. The menu owns the typing buffer while it has focus. */
    static Row field(ClintMenuScreen screen, String id, String label, Supplier<String> value,
                     Consumer<String> changed) {
        Row row = new Row(18, (g, x, y, w, mx, my) -> {
            int lw = label.isEmpty() ? 0 : Math.min(w / 2, Ui.width(label) + 8);
            Ui.text(g, label, x + 2, y + 5, Ui.MUTED);
            boolean focused = screen.isFocused(id);
            Ui.round(g, x + lw, y + 1, w - lw, 15, focused ? 0xFF343843 : 0xFF23262D);
            String shown = focused ? screen.buffer() : value.get();
            while (Ui.width(shown) > w - lw - 16 && !shown.isEmpty()) {
                shown = shown.substring(1);
            }
            boolean caret = focused && System.currentTimeMillis() / 500 % 2 == 0;
            Ui.text(g, shown + (caret ? "_" : ""), x + lw + 5, y + 5, Ui.TEXT);
        });
        row.click = (lx, ly, w, button) -> {
            screen.focus(id, value.get(), changed);
            return true;
        };
        return row;
    }
}
