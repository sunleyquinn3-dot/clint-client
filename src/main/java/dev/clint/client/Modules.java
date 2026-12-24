package dev.clint.client;

import java.util.ArrayList;
import java.util.List;

/** Every module and its settings with their defaults. */
final class Modules {
    static final List<Module> ALL = new ArrayList<>();

    private static Module add(String id, String name, boolean toggleable, String description) {
        Module module = new Module(id, name, toggleable, description);
        ALL.add(module);
        return module;
    }

    static final Module BASE = add("base_finder", "Base Finder", true,
            "Scores loaded chunks for signs of building. A clue, never proof.").add(
            Setting.number("sensitivity", "Sensitivity", 1.0, 0.25, 2.0, 0.05, "Multiplies every score."),
            Setting.number("possible", "Possible at score", 25, 5, 95, 1, "Lower scores are Unlikely."),
            Setting.number("likely", "Likely at score", 60, 10, 100, 1, "Definite needs your confirmation."),
            Setting.number("record", "Record from score", 25, 1, 100, 1, "Lowest score saved as a discovery."),
            Setting.number("group", "Group within blocks", 32, 8, 96, 8, "Nearby findings merge into one."));

    static final Module BLOCK = add("block_esp", "Block ESP", true,
            "Highlights the blocks you pick, through walls.").add(
            Setting.choice("mode", "Render mode", "Outline", "How blocks are drawn.",
                    "Outline", "Filled", "Outline+Fill", "Tracers", "Grouped"),
            Setting.number("width", "Outline thickness", 2, 1, 8, 0.5, "Line width."),
            Setting.number("fill", "Fill opacity", 0.20, 0.05, 0.9, 0.05, "Used by the filled modes."),
            Setting.number("min", "Minimum distance", 0, 0, 128, 4, "Hide closer blocks."),
            Setting.number("max", "Maximum distance", 128, 16, 512, 16, "Hide farther blocks."),
            Setting.number("group", "Group within blocks", 4, 1, 32, 1, "Used by Grouped mode."));

    static final Module CHUNKS = add("suspicious_chunks", "Suspicious Chunks", true,
            "Outlines only the chunks that score at or above your minimum.").add(
            Setting.choice("minimum", "Minimum confidence", "Possible", "Lower chunks stay invisible.",
                    "Unlikely", "Possible", "Likely", "Definite"),
            Setting.toggle("fill_on", "Transparent fill", false, "Fill as well as outline."),
            Setting.number("fill", "Fill opacity", 0.10, 0.05, 0.6, 0.05, "Fill strength."),
            Setting.number("opacity", "Outline opacity", 1.0, 0.1, 1.0, 0.1, "Outline strength."),
            Setting.number("width", "Outline thickness", 2, 1, 8, 0.5, "Line width."),
            Setting.number("height", "Box height", 32, 1, 384, 8, "Reaches bedrock; this sets the top above you."),
            Setting.number("distance", "Render distance", 192, 32, 512, 16, "In blocks."),
            Setting.number("expire", "Forget after minutes", 30, 1, 240, 1, "Drops old unloaded results."),
            Setting.color("c_unlikely", "Unlikely colour", 0xFF9E9E9E, "Grey by default."),
            Setting.color("c_possible", "Possible colour", 0xFFFFEB3B, "Yellow by default."),
            Setting.color("c_likely", "Likely colour", 0xFFFF9800, "Orange by default."),
            Setting.color("c_definite", "Definite colour", 0xFFF44336, "Red by default."),
            Setting.color("c_marked", "Marked colour", 0xFFAB47BC, "Chunks you marked yourself."));

    static final Module STASH = add("stash_finder", "Stash Finder", true,
            "Finds groups of storage blocks. Contents are only known after you open one.").add(
            Setting.number("minimum", "Minimum storage", 4, 1, 64, 1, "Blocks needed for a report."),
            Setting.number("group", "Group distance", 12, 2, 64, 1, "Max gap between members."),
            Setting.choice("mode", "Render mode", "Individual", "Boxes per block or per group.",
                    "Individual", "Grouped"),
            Setting.number("distance", "Render distance", 128, 16, 512, 16, "In blocks."));

    static final Module AMETHYST = add("amethyst_finder", "Amethyst Finder", true,
            "Finds amethyst growth stages. Amethyst grows naturally.").add(
            Setting.number("group", "Group distance", 8, 1, 32, 1, "Nearby crystals count together."),
            Setting.number("distance", "Render distance", 96, 16, 512, 16, "In blocks."));

    static final Module PLANT = add("plant_finder", "Plant Finder", true,
            "Finds plants. Natural plants are not evidence of a base.").add(
            Setting.number("minimum", "Minimum count", 8, 1, 128, 1, "Plants needed for a report."),
            Setting.number("group", "Group radius", 8, 1, 32, 1, "Max gap between members."),
            Setting.toggle("grown", "Fully grown only", false, "For plants with an age."),
            Setting.toggle("berries", "Cave vines with berries only", false, "Skips empty vines."),
            Setting.number("distance", "Render distance", 64, 16, 256, 16, "In blocks."));

    static final Module SPOTS = add("base_spots", "Base Spots", true,
            "Marks chunks with no tunnels or caves just above bedrock.").add(
            Setting.number("height", "Blocks above bedrock to check", 20, 4, 64, 1, "Depth of the layer."),
            Setting.number("open", "Allowed open blocks", 16, 0, 512, 4, "0 means completely solid."),
            Setting.number("radius", "Scan radius (chunks)", 8, 1, 16, 1, "Capped by render distance."),
            Setting.color("color", "Highlight colour", 0xFF66BB6A, "Colour of good chunks."));

    static final Module EAT = add("auto_eat", "Auto Eat", true,
            "Eats from your hotbar when hunger is low. Skips harmful food and golden apples.").add(
            Setting.number("below", "Eat at hunger", 14, 1, 19, 1, "20 is full."));

    static final Module BUILDER = add("builder", "Auto Builder", true,
            "Builds a .litematic from the bottom up. You supply the materials.").add(
            Setting.number("delay", "Ticks between blocks", 4, 1, 20, 1, "Higher is slower and steadier."),
            Setting.number("reach", "Reach", 4.0, 2.0, 4.5, 0.25, "In blocks."),
            Setting.toggle("walk", "Walk to blocks", true, "Straight lines on safe ground only."),
            Setting.number("health", "Stop below health", 10, 1, 19, 1, "20 is full."));

    static final Module DIGGER = add("digger", "Auto Digger", true,
            "Digs out the space between two corners by itself, top layer first.").add(
            Setting.number("reach", "Reach", 4.0, 2.0, 4.5, 0.25, "In blocks."),
            Setting.number("health", "Stop below health", 10, 1, 19, 1, "20 is full."),
            Setting.toggle("full", "Stop when inventory is full", true, "Otherwise drops are left behind."));

    static final Module RADAR = add("player_radar", "Player Radar", true,
            "Lists players your game currently has loaded.").add(
            Setting.number("radius", "Radius", 128, 16, 512, 16, "In blocks."),
            Setting.toggle("notify", "Notify on arrival", false, "Toast when someone comes into range."),
            Setting.toggle("boxes", "Box friends and selected", true, "Outline them in the world."),
            Setting.color("friend", "Friend colour", 0xFF66BB6A, "Used for friends."));

    static final Module FREECAM = add("freecam", "Freecam", true,
            "Moves the camera while your player stands still.").add(
            Setting.number("speed", "Speed", 10, 1, 60, 1, "Blocks per second."),
            Setting.number("sprint", "Sprint speed", 30, 2, 120, 2, "While holding sprint."),
            Setting.number("smooth", "Smoothing", 0.35, 0, 0.9, 0.05, "0 is instant."),
            Setting.number("limit", "Distance limit", 96, 8, 256, 8, "Max blocks from your player."),
            Setting.toggle("marker", "Mark original position", true, "Box where you are standing."),
            Setting.toggle("damage", "Exit when hurt", true, "Restores the camera if you take damage."));

    static final Module DISCOVERIES = add("discoveries", "Discoveries", false,
            "Everything the finders have recorded in this world.");

    static final Module WAYPOINTS = add("waypoints", "Waypoints", true,
            "Saved places, drawn as beams.").add(
            Setting.number("distance", "Render distance", 2000, 64, 30000, 64, "In blocks."));

    static final Module PERFORMANCE = add("performance", "Performance", false,
            "Limits for scanning and drawing.").add(
            Setting.choice("preset", "Preset", "Balanced", "Choosing one sets the values below.",
                    "Low", "Balanced", "High", "Custom"),
            Setting.number("radius", "Scan radius (chunks)", 6, 1, 16, 1, "Capped by loaded chunks."),
            Setting.number("budget", "Chunks per tick", 3, 1, 24, 1, "Processing limit."),
            Setting.number("interval", "Rescan every (seconds)", 5, 1, 60, 1, "For loaded chunks."),
            Setting.number("boxes", "Max boxes drawn", 500, 50, 3000, 50, "Rendering limit."),
            Setting.number("memory", "Max stored blocks", 60000, 5000, 300000, 5000, "Cache limit."));

    static final Module SETTINGS = add("settings", "Settings", false,
            "Menu appearance, notifications and profiles.").add(
            Setting.color("accent", "Accent colour", 0xFF4FD1C5, "Menu highlight."),
            Setting.number("scale", "Menu scale", 1.0, 0.6, 1.5, 0.05, "Size of this menu."),
            Setting.toggle("toasts", "Toast notifications", true, "Temporary pop-ups."),
            Setting.toggle("chat", "Chat notifications", false, "Only you see them."),
            Setting.toggle("sound", "Notification sound", true, ""),
            Setting.toggle("n_base", "Notify: bases and chunks", true, ""),
            Setting.toggle("n_stash", "Notify: storage", true, ""),
            Setting.toggle("n_amethyst", "Notify: amethyst", true, ""),
            Setting.toggle("n_plant", "Notify: plants", false, ""),
            Setting.choice("n_min", "Minimum confidence to notify", "Unlikely", "",
                    "Unlikely", "Possible", "Likely", "Definite"),
            Setting.number("n_time", "Duration (seconds)", 5, 1, 20, 1, ""),
            Setting.number("n_cooldown", "Cooldown (seconds)", 3, 0, 120, 1, "Per category."),
            Setting.number("n_max", "Max on screen", 3, 1, 8, 1, ""),
            Setting.choice("n_pos", "Position", "Top right", "",
                    "Top right", "Top left", "Bottom right", "Bottom left"),
            Setting.toggle("tooltips", "Crosshair tooltips", true, "Info about the highlight you look at."));

    static {
        WAYPOINTS.enabled = true;
    }

    static void applyPreset() {
        Module p = PERFORMANCE;
        double[] v = switch (p.get("preset").text()) {
            case "Low" -> new double[] {4, 1, 10, 200, 20000};
            case "Balanced" -> new double[] {6, 3, 5, 500, 60000};
            case "High" -> new double[] {10, 8, 3, 1500, 150000};
            default -> null;
        };
        if (v != null) {
            String[] ids = {"radius", "budget", "interval", "boxes", "memory"};
            for (int i = 0; i < ids.length; i++) {
                p.get(ids[i]).set(v[i]);
            }
        }
    }
}
