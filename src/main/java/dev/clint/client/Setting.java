package dev.clint.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.List;
import java.util.Locale;

/** One configurable value. The GUI, saving, validation and reset all work from this. */
public final class Setting {
    public enum Type { TOGGLE, NUMBER, COLOR, CHOICE }

    public final String id;
    public final String name;
    public final String help;
    public final Type type;
    private final Object fallback;
    private Object value;
    public double min, max, step = 1;
    public List<String> choices = List.of();

    private Setting(String id, String name, String help, Type type, Object fallback) {
        this.id = id;
        this.name = name;
        this.help = help;
        this.type = type;
        this.fallback = fallback;
        this.value = fallback;
    }

    static Setting toggle(String id, String name, boolean value, String help) {
        return new Setting(id, name, help, Type.TOGGLE, value);
    }

    static Setting number(String id, String name, double value, double min, double max, double step, String help) {
        Setting s = new Setting(id, name, help, Type.NUMBER, value);
        s.min = min;
        s.max = max;
        s.step = step;
        return s;
    }

    static Setting color(String id, String name, int argb, String help) {
        return new Setting(id, name, help, Type.COLOR, argb);
    }

    static Setting choice(String id, String name, String value, String help, String... choices) {
        Setting s = new Setting(id, name, help, Type.CHOICE, value);
        s.choices = List.of(choices);
        return s;
    }

    public boolean on() {
        return (Boolean) value;
    }

    public double num() {
        return (Double) value;
    }

    public int integer() {
        return (int) Math.round((Double) value);
    }

    public int color() {
        return (Integer) value;
    }

    public String text() {
        return (String) value;
    }

    /** Invalid input is ignored or clamped, so a bad file can never break a module. */
    public void set(Object next) {
        switch (type) {
            case TOGGLE -> {
                if (next instanceof Boolean b) {
                    value = b;
                }
            }
            case NUMBER -> {
                if (next instanceof Number n && Double.isFinite(n.doubleValue())) {
                    double snapped = Math.round(n.doubleValue() / step) * step;
                    value = Math.max(min, Math.min(max, snapped));
                }
            }
            case COLOR -> {
                if (next instanceof Number n) {
                    value = 0xFF000000 | n.intValue();
                }
            }
            case CHOICE -> {
                if (next instanceof String s && choices.contains(s)) {
                    value = s;
                }
            }
        }
    }

    public void reset() {
        value = fallback;
    }

    public String display() {
        return switch (type) {
            case TOGGLE -> on() ? "On" : "Off";
            case NUMBER -> step >= 1 ? String.valueOf(integer()) : String.format(Locale.ROOT, "%.2f", num());
            case COLOR -> String.format("#%06X", color() & 0xFFFFFF);
            case CHOICE -> text();
        };
    }

    JsonElement toJson() {
        if (value instanceof Boolean b) {
            return new JsonPrimitive(b);
        }
        if (value instanceof Number n) {
            return new JsonPrimitive(n);
        }
        return new JsonPrimitive((String) value);
    }

    void fromJson(JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) {
            return;
        }
        JsonPrimitive p = element.getAsJsonPrimitive();
        if (p.isBoolean()) {
            set(p.getAsBoolean());
        } else if (p.isNumber()) {
            set(p.getAsNumber());
        } else {
            set(p.getAsString());
        }
    }
}
