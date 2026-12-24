package dev.clint.client;

import java.util.ArrayList;
import java.util.List;

/** A GUI category. Some can be switched on and off, the others are just pages. */
public final class Module {
    public final String id;
    public final String name;
    public final String description;
    public final boolean toggleable;
    public final List<Setting> settings = new ArrayList<>();
    public boolean enabled;
    /** GLFW key code, or -1 for none. */
    public int key = -1;

    Module(String id, String name, boolean toggleable, String description) {
        this.id = id;
        this.name = name;
        this.toggleable = toggleable;
        this.description = description;
    }

    Module add(Setting... more) {
        settings.addAll(List.of(more));
        return this;
    }

    Setting get(String settingId) {
        for (Setting setting : settings) {
            if (setting.id.equals(settingId)) {
                return setting;
            }
        }
        throw new IllegalArgumentException(id + "." + settingId);
    }

    void reset() {
        settings.forEach(Setting::reset);
        key = -1;
    }
}
