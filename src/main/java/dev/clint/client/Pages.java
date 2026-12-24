package dev.clint.client;

import net.minecraft.world.phys.BlockHitResult;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;

/** Builds the list of rows for whichever category is open. */
final class Pages {
    private static final Set<String> expanded = new HashSet<>();
    private static String blockQuery = "";
    private static String excludeQuery = "";
    private static String profileName = "";
    private static String message = "";
    private static String categoryFilter = "All";
    private static String dimensionFilter = "All";
    private static String sort = "Newest";

    private final ClintMenuScreen screen;
    private final List<Row> rows = new ArrayList<>();
    private final Minecraft client = Minecraft.getInstance();

    private Pages(ClintMenuScreen screen) {
        this.screen = screen;
    }

    static List<Row> build(ClintMenuScreen screen, Module module) {
        Pages p = new Pages(screen);
        p.header(module);
        if (module == Modules.BASE) {
            p.base();
        } else if (module == Modules.BLOCK) {
            p.blocks();
        } else if (module == Modules.CHUNKS) {
            p.chunks();
        } else if (module == Modules.STASH) {
            p.finder(BlockEsp.STASH, Finders.stashes);
        } else if (module == Modules.AMETHYST) {
            p.finder(BlockEsp.AMETHYST, Finders.crystals);
        } else if (module == Modules.PLANT) {
            p.finder(BlockEsp.PLANTS, Finders.plants);
        } else if (module == Modules.SPOTS) {
            p.spots();
        } else if (module == Modules.BUILDER) {
            p.builder();
        } else if (module == Modules.DIGGER) {
            p.digger();
        } else if (module == Modules.RADAR) {
            p.radar();
        } else if (module == Modules.DISCOVERIES) {
            p.discoveries();
        } else if (module == Modules.WAYPOINTS) {
            p.waypoints();
        } else if (module == Modules.SETTINGS) {
            p.profiles();
        }
        return p.rows;
    }

    private void add(Row row) {
        rows.add(row);
    }

    private static void flip(String key) {
        if (!expanded.remove(key)) {
            expanded.add(key);
        }
    }

    private static void changed(Module module, Setting setting) {
        if (module == Modules.PERFORMANCE) {
            if (setting.id.equals("preset")) {
                Modules.applyPreset();
            } else {
                module.get("preset").set("Custom");
            }
        }
        Config.markDirty();
    }

    private void header(Module m) {
        add(new Row(26, (g, x, y, w, mx, my) -> {
            Ui.round(g, x, y, w, 24, 0xFF23262D);
            Ui.text(g, m.name, x + 6, y + 4, Ui.TEXT);
            String state = !m.toggleable ? "" : m.enabled ? "Running" : "Off";
            Ui.text(g, state, x + 6, y + 14, m.enabled ? Ui.accent() : Ui.MUTED);
            if (m.toggleable) {
                Ui.drawSwitch(g, m.id, x + w - 30, y + 7, m.enabled);
            }
        }).onClick(() -> ClintClient.toggle(m)).tip(m.description));
        add(Row.text(m.description, Ui.MUTED));
        if (m.toggleable) {
            String key = screen.binding(m) ? "Press a key (Esc clears)" : ClintMenuScreen.keyName(m.key);
            add(Row.entry("Keybind", Ui.TEXT, key, () -> screen.bind(m)));
        }
        if (m.settings.isEmpty()) {
            return;
        }
        boolean open = !expanded.contains("closed:" + m.id);
        add(Row.entry("Settings", Ui.TEXT, open ? "hide" : "show", () -> flip("closed:" + m.id)).search(null));
        if (!open) {
            return;
        }
        for (Setting s : m.settings) {
            switch (s.type) {
                case TOGGLE -> add(Row.toggle(m.id + s.id, s.name, Ui.TEXT, s::on, () -> {
                    s.set(!s.on());
                    changed(m, s);
                }).tip(s.help));
                case NUMBER -> add(Row.number(s, () -> changed(m, s)));
                case CHOICE -> add(Row.choice(s, () -> changed(m, s)));
                case COLOR -> color(m.id + s.id, s.name, s.color(), c -> {
                    s.set(c);
                    changed(m, s);
                });
            }
        }
        add(Row.buttons(Row.button("Reset settings", () -> {
            m.reset();
            Config.markDirty();
        })));
    }

    private void color(String id, String label, int color, java.util.function.IntConsumer set) {
        Row row = new Row(18, (g, x, y, w, mx, my) -> {
            Ui.text(g, label, x + 2, y + 5, Ui.TEXT);
            String hex = screen.isFocused(id) ? "#" + screen.buffer() + "_"
                    : String.format("#%06X", color & 0xFFFFFF);
            Ui.text(g, hex, x + w - Ui.width(hex) - 20, y + 5, Ui.MUTED);
            Ui.round(g, x + w - 15, y + 3, 13, 11, color);
        });
        // Swatch cycles the palette; the hex code can be typed.
        row.click = (lx, ly, w, button) -> {
            if (lx >= w - 18) {
                set.accept(Ui.nextColor(color));
            } else {
                screen.focus(id, "", text -> {
                    String hex = text.replace("#", "");
                    if (hex.matches("[0-9a-fA-F]{6}")) {
                        set.accept(0xFF000000 | Integer.parseInt(hex, 16));
                    }
                });
            }
            return true;
        };
        row.search = label;
        add(row);
    }

    private void base() {
        add(Row.heading("Ignored blocks (not counted in scores)"));
        add(Row.field(screen, "exclude", "Block id", () -> excludeQuery, t -> excludeQuery = t));
        add(Row.buttons(Row.button("Ignore", () -> {
            String id = excludeQuery.contains(":") ? excludeQuery : "minecraft:" + excludeQuery;
            if (BlockEsp.block(id) != null && !Config.excluded.contains(id)) {
                Config.excluded.add(id);
                excludeQuery = "";
                Config.markDirty();
                Scanner.clear();
            }
        })));
        for (String id : Config.excluded) {
            add(Row.entry(BlockEsp.name(id), Ui.TEXT, "remove", () -> {
                Config.excluded.remove(id);
                Config.markDirty();
                Scanner.clear();
            }));
        }
        add(Row.text("Results are listed under Discoveries.", Ui.MUTED));
    }

    private void blocks() {
        add(Row.heading("Add blocks"));
        add(Row.field(screen, "blocksearch", "Search", () -> blockQuery, t -> blockQuery = t));
        String query = blockQuery.toLowerCase(Locale.ROOT).trim();
        if (query.length() >= 2) {
            int shown = 0;
            for (Block block : BuiltInRegistries.BLOCK) {
                String id = BlockEsp.id(block);
                String name = block.getName().getString();
                if ((id.contains(query) || name.toLowerCase(Locale.ROOT).contains(query))
                        && Config.picks.stream().noneMatch(p -> p.id.equals(id))) {
                    add(Row.entry(name, Ui.TEXT, "add", () -> pick(id)).search(null));
                    if (++shown == 12) {
                        break;
                    }
                }
            }
        }
        add(Row.buttons(BlockEsp.CATEGORIES.entrySet().stream()
                .map(e -> Row.button("+ " + e.getKey(), () -> {
                    for (String name : e.getValue()) {
                        pick("minecraft:" + name);
                    }
                })).toArray(Row.Button[]::new)));
        add(Row.heading("Your blocks (" + Config.picks.size() + ")"));
        for (Config.BlockPick pick : Config.picks) {
            String name = BlockEsp.name(pick.id);
            add(Row.toggle("pick" + pick.id, name, pick.color, () -> pick.on, () -> {
                pick.on = !pick.on;
                Config.markDirty();
            }));
            add(Row.buttons(
                    new Row.Button("Colour", pick.color, () -> {
                        pick.color = Ui.nextColor(pick.color);
                        Config.markDirty();
                    }),
                    Row.button(expanded.contains(pick.id) ? "Less" : "More", () -> flip(pick.id)),
                    Row.button("Remove", () -> {
                        Config.picks.remove(pick);
                        Config.markDirty();
                    })).search(name));
            if (expanded.contains(pick.id)) {
                color("hex" + pick.id, "Exact colour", pick.color, c -> {
                    pick.color = c;
                    Config.markDirty();
                });
                add(Row.field(screen, "state" + pick.id, "State filter", () -> pick.state, t -> {
                    pick.state = t;
                    Config.markDirty();
                }).tip("For example age=7 or berries=true"));
            }
        }
    }

    private static void pick(String id) {
        if (BlockEsp.block(id) != null && Config.picks.stream().noneMatch(p -> p.id.equals(id))) {
            Config.picks.add(new Config.BlockPick(id, Ui.PALETTE[Config.picks.size() % Ui.PALETTE.length]));
            Config.markDirty();
        }
    }

    private void finder(List<Config.BlockPick> entries, List<Finders.Group> groups) {
        add(Row.heading("Block types (click Colours to change colours)"));
        boolean colors = expanded.contains("colors");
        add(Row.buttons(Row.button(colors ? "Done" : "Colours", () -> flip("colors"))));
        for (Config.BlockPick entry : entries) {
            Config.BlockPick current = BlockEsp.choice(entry);
            String name = BlockEsp.name(entry.id);
            if (colors) {
                color("f" + entry.id, name, current.color, c -> BlockEsp.edit(entry).color = c);
            } else {
                add(Row.toggle("f" + entry.id, name, current.color, () -> BlockEsp.choice(entry).on, () -> {
                    Config.BlockPick edit = BlockEsp.edit(entry);
                    edit.on = !edit.on;
                }));
            }
        }
        int total = groups.stream().mapToInt(g -> g.members().size()).sum();
        add(Row.heading("Found: " + total + " blocks in " + groups.size() + " groups"));
        for (Finders.Group group : groups.stream().limit(50).toList()) {
            BlockPos c = group.center();
            String kinds = group.counts().entrySet().stream()
                    .map(e -> e.getValue() + " " + BlockEsp.name(e.getKey())).limit(3)
                    .reduce((a, b) -> a + ", " + b).orElse("");
            add(Row.entry(kinds, group.confidence().color, c.getX() + " " + c.getY() + " " + c.getZ(),
                    () -> flip("g" + c)));
            if (expanded.contains("g" + c)) {
                add(Row.text("Confidence: " + group.confidence().label, Ui.MUTED));
                add(Row.buttons(Row.button("Save as waypoint", () ->
                        waypoint(group.category(), group.category(), dimension(), c.getX(), c.getY(), c.getZ()))));
            }
        }
    }

    private String dimension() {
        return client.level.dimension().identifier().toString();
    }

    private static void waypoint(String name, String category, String dimension, int x, int y, int z) {
        if (Store.data.waypoints.stream().anyMatch(w -> w.x == x && w.y == y && w.z == z
                && w.dimension.equals(dimension))) {
            return;
        }
        Store.Waypoint w = new Store.Waypoint();
        w.name = name;
        w.category = category;
        w.dimension = dimension;
        w.x = x;
        w.y = y;
        w.z = z;
        Store.data.waypoints.add(w);
        Store.markDirty();
    }

    private void chunks() {
        ChunkPos here = client.player.chunkPosition();
        add(Row.buttons(Row.button("Mark / unmark my chunk", () -> {
            String key = dimension() + "|" + here.x + "|" + here.z;
            if (!Store.data.markedChunks.remove(key)) {
                Store.data.markedChunks.add(key);
                long id = ChunkPos.asLong(here.x, here.z);
                Finders.chunkResults.computeIfAbsent(id, k -> {
                    Finders.ChunkResult r = new Finders.ChunkResult(here.x, here.z);
                    r.dimension = dimension();
                    r.first = r.last = System.currentTimeMillis();
                    r.y = client.player.getBlockY();
                    return r;
                });
            }
            Store.markDirty();
        })));
        add(Row.heading("Chunk history (this session)"));
        Finders.chunkResults.values().stream()
                .sorted(Comparator.comparingInt((Finders.ChunkResult c) -> c.score).reversed())
                .limit(100).forEach(c -> {
                    Confidence level = c.confidence();
                    add(Row.entry("Chunk " + c.x + ", " + c.z + (c.marked() ? " (marked)" : ""), level.color,
                            level.label, () -> flip("c" + c.key())));
                    if (!expanded.contains("c" + c.key())) {
                        return;
                    }
                    add(Row.text("World X " + c.x * 16 + " to " + (c.x * 16 + 15) + ", Z " + c.z * 16
                            + " to " + (c.z * 16 + 15), Ui.TEXT));
                    add(Row.text("Score " + c.score + " | " + c.dimension, Ui.MUTED));
                    c.reasons.forEach(r -> add(Row.text("- " + r, Ui.MUTED)));
                    c.counts.forEach((id, n) -> add(Row.text("   " + n + " x " + BlockEsp.name(id), Ui.MUTED)));
                    boolean loaded = Scanner.chunks.containsKey(ChunkPos.asLong(c.x, c.z));
                    add(Row.text("First " + Notify.time(c.first) + " | last " + Notify.time(c.last)
                            + (loaded ? " | loaded" : " | not loaded"), Ui.MUTED));
                    add(Row.buttons(Row.button("Waypoint", () -> waypoint("Chunk " + c.x + " " + c.z,
                            "Chunk", c.dimension, c.x * 16 + 8, c.y, c.z * 16 + 8))));
                });
    }

    private void spots() {
        if (!SpotFinder.supported(client)) {
            add(Row.text("The End has no bedrock floor.", Ui.MUTED));
            return;
        }
        if (!Modules.SPOTS.enabled) {
            add(Row.text("Turn this on to scan the chunks around you.", Ui.MUTED));
            return;
        }
        var best = SpotFinder.best(client);
        add(Row.heading(best.size() + " good of " + SpotFinder.scanned.size() + " chunks scanned"));
        for (SpotFinder.Spot spot : best.stream().limit(30).toList()) {
            int x = spot.x() * 16 + 8, z = spot.z() * 16 + 8;
            add(Row.entry("X " + x + "  Z " + z + "  (" + spot.open() + " open)",
                    Modules.SPOTS.get("color").color(), Math.round(SpotFinder.distance(client, spot)) + "m",
                    () -> flip("s" + x + "," + z)));
            if (expanded.contains("s" + x + "," + z)) {
                add(Row.buttons(Row.button("Save as waypoint", () ->
                        waypoint("Base spot", "Base spot", dimension(), x, spot.floor() + 1, z))));
            }
        }
    }

    private void builder() {
        add(Row.heading("Status"));
        add(Row.text(Builder.status, Ui.TEXT));
        add(Row.heading("Schematics (.minecraft/schematics)"));
        List<String> files = Builder.files();
        if (files.isEmpty()) {
            add(Row.text("Put a .litematic file in that folder.", Ui.MUTED));
        }
        for (String name : files) {
            add(Row.entry(name, name.equals(Builder.loaded) ? Ui.accent() : Ui.TEXT, "load",
                    () -> Builder.load(name)));
        }
        if (Builder.loaded.isEmpty()) {
            return;
        }
        add(Row.buttons(Row.button("Place here", () ->
                Builder.placeAt(client.player.blockPosition().offset(1, 0, 1)))));
        if (!Builder.placed()) {
            return;
        }
        BlockPos o = Builder.origin();
        add(Row.buttons(Row.button("Clear preview", () -> {
            Modules.BUILDER.enabled = false;
            Builder.reset();
        })));
        if (!Builder.placed()) {
            return;
        }
        if (Builder.blocked > 0) {
            add(Row.text(Builder.blocked + " spots have a different block in the way.", 0xFFFF9800));
        }
        add(Row.text("Corner at X " + o.getX() + "  Y " + o.getY() + "  Z " + o.getZ(), Ui.MUTED));
        add(Row.buttons(Row.button("X-", () -> Builder.nudge(-1, 0, 0)), Row.button("X+", () -> Builder.nudge(1, 0, 0)),
                Row.button("Y-", () -> Builder.nudge(0, -1, 0)), Row.button("Y+", () -> Builder.nudge(0, 1, 0)),
                Row.button("Z-", () -> Builder.nudge(0, 0, -1)), Row.button("Z+", () -> Builder.nudge(0, 0, 1))));
        add(Row.heading("Still needed (you have / need)"));
        Builder.remaining.forEach((id, need) -> {
            int have = Builder.carried(client, id);
            add(Row.text(BlockEsp.name(id) + ": " + have + " / " + need, have >= need ? Ui.TEXT : 0xFFFF9800));
        });
        if (!Builder.skipped.isEmpty()) {
            add(Row.heading("Skipped (place these yourself)"));
            Builder.skipped.forEach((name, n) -> add(Row.text(n + " x " + name, Ui.MUTED)));
        }
    }

    private void digger() {
        add(Row.heading("Status"));
        add(Row.text(Digger.status, Ui.TEXT));
        add(Row.heading("Corners (x y z)"));
        corner(1, () -> Digger.first, t -> Digger.first = t);
        corner(2, () -> Digger.second, t -> Digger.second = t);
        add(Row.buttons(Row.button("Clear corners", Digger::reset)));
    }

    private void corner(int number, Supplier<String> value, Consumer<String> changed) {
        Consumer<String> set = t -> {
            if (!t.equals(value.get())) {
                changed.accept(t);
                Digger.changed();
            }
        };
        add(Row.field(screen, "corner" + number, "Corner " + number, value, set));
        add(Row.buttons(
                Row.button("Use block I'm looking at", () -> {
                    if (client.hitResult instanceof BlockHitResult hit
                            && !client.level.getBlockState(hit.getBlockPos()).isAir()) {
                        set.accept(Digger.text(hit.getBlockPos()));
                    }
                }),
                Row.button("Use where I stand", () -> set.accept(Digger.text(client.player.blockPosition())))));
    }

    private void radar() {
        if (!Modules.RADAR.enabled) {
            add(Row.text("Turn the radar on to list players.", Ui.MUTED));
        } else {
            var players = Radar.players(client);
            add(Row.heading("Players in range (" + players.size() + ")"));
            for (var p : players) {
                String name = p.getName().getString();
                double dx = p.getX() - client.player.getX(), dz = p.getZ() - client.player.getZ();
                long dy = Math.round(p.getY() - client.player.getY());
                String info = Math.round(p.distanceTo(client.player)) + "m " + Radar.direction(dx, dz)
                        + (dy >= 0 ? " +" : " ") + dy + " Y";
                int color = Radar.isFriend(name) ? Modules.RADAR.get("friend").color() : Ui.TEXT;
                boolean chosen = p.getUUID().equals(Radar.selected);
                add(Row.entry((chosen ? "> " : "") + name, color, info,
                        () -> Radar.selected = chosen ? null : p.getUUID()));
                if (chosen) {
                    add(Row.buttons(Row.button(Radar.isFriend(name) ? "Remove friend" : "Add friend",
                            () -> Radar.toggleFriend(name))));
                }
            }
        }
        add(Row.heading("Friends"));
        for (String friend : List.copyOf(Store.data.friends)) {
            add(Row.entry(friend, Modules.RADAR.get("friend").color(), "remove", () -> Radar.toggleFriend(friend)));
        }
    }

    private static String next(List<String> options, String current) {
        return options.get((options.indexOf(current) + 1) % options.size());
    }

    private void discoveries() {
        List<Store.Discovery> all = Store.data.discoveries;
        List<String> categories = new ArrayList<>(List.of("All"));
        all.stream().map(d -> d.category).distinct().sorted().forEach(categories::add);
        List<String> dimensions = new ArrayList<>(List.of("All"));
        all.stream().map(d -> d.dimension).distinct().sorted().forEach(dimensions::add);
        add(Row.entry("Category", Ui.TEXT, categoryFilter,
                () -> categoryFilter = next(categories, categoryFilter)).search(null));
        add(Row.entry("Dimension", Ui.TEXT, dimensionFilter.replace("minecraft:", ""),
                () -> dimensionFilter = next(dimensions, dimensionFilter)).search(null));
        add(Row.entry("Sort by", Ui.TEXT, sort,
                () -> sort = next(List.of("Newest", "Score", "Distance"), sort)).search(null));
        add(Row.buttons(Row.button("Export", () -> message = Store.export()),
                Row.button("Import", () -> message = Store.importFile())));
        if (!message.isEmpty()) {
            add(Row.text(message, Ui.MUTED));
        }
        BlockPos me = client.player.blockPosition();
        Comparator<Store.Discovery> order = switch (sort) {
            case "Score" -> Comparator.comparingInt((Store.Discovery d) -> d.score).reversed();
            case "Distance" -> Comparator.comparingDouble((Store.Discovery d) ->
                    d.dimension.equals(dimension()) ? me.distSqr(new BlockPos(d.x, d.y, d.z)) : Double.MAX_VALUE);
            default -> Comparator.comparingLong((Store.Discovery d) -> d.first).reversed();
        };
        List<Store.Discovery> shown = all.stream()
                .filter(d -> categoryFilter.equals("All") || d.category.equals(categoryFilter))
                .filter(d -> dimensionFilter.equals("All") || d.dimension.equals(dimensionFilter))
                .filter(d -> screen.matches(d.name + " " + d.category + " " + d.notes + " " + d.blocks))
                .sorted(order).toList();
        add(Row.heading(shown.size() + " discoveries"));
        shown.stream().limit(100).forEach(this::discovery);
    }

    private void discovery(Store.Discovery d) {
        Confidence level = d.confidence();
        String status = d.falsePositive ? "false positive" : d.investigated ? "investigated" : level.label;
        add(Row.entry(d.name, d.falsePositive ? Ui.MUTED : level.color, status, () -> flip("d" + d.id))
                .search(null));
        if (!expanded.contains("d" + d.id)) {
            return;
        }
        boolean current = System.currentTimeMillis() - d.last < 5000;
        add(Row.text("X " + d.x + "  Y " + d.y + "  Z " + d.z + "  " + d.dimension, Ui.TEXT));
        add(Row.text(level.label + " (score " + d.score + ") | "
                + (current ? "detected now" : "not detected now"), Ui.MUTED));
        add(Row.text("First " + Notify.time(d.first) + " | last " + Notify.time(d.last), Ui.MUTED));
        d.reasons.forEach(r -> add(Row.text("- " + r, Ui.MUTED)));
        d.blocks.forEach(b -> add(Row.text("   " + b, Ui.MUTED)));
        add(Row.field(screen, "name" + d.id, "Name", () -> d.name, t -> {
            d.name = t;
            Store.markDirty();
        }));
        add(Row.field(screen, "notes" + d.id, "Notes", () -> d.notes, t -> {
            d.notes = t;
            Store.markDirty();
        }));
        add(Row.buttons(
                Row.button(d.investigated ? "Not investigated" : "Investigated", () -> {
                    d.investigated = !d.investigated;
                    Store.markDirty();
                }),
                Row.button(d.falsePositive ? "Restore" : "False positive", () -> {
                    d.falsePositive = !d.falsePositive;
                    d.confirmed = false;
                    Store.markDirty();
                })));
        add(Row.buttons(
                Row.button(d.confirmed ? "Unconfirm" : "Confirm player-built", () -> {
                    d.confirmed = !d.confirmed;
                    d.falsePositive = false;
                    Store.markDirty();
                }),
                Row.button("Waypoint", () -> waypoint(d.name, d.category, d.dimension, d.x, d.y, d.z)),
                new Row.Button("Delete", 0xFFEF5350, () -> {
                    Store.data.discoveries.remove(d);
                    Store.markDirty();
                })));
    }

    private void waypoints() {
        add(Row.buttons(Row.button("Add at my position", () -> {
            BlockPos p = client.player.blockPosition();
            waypoint("Waypoint " + (Store.data.waypoints.size() + 1), "General", dimension(),
                    p.getX(), p.getY(), p.getZ());
        })));
        add(Row.heading(Store.data.waypoints.size() + " waypoints"));
        int index = 0;
        for (Store.Waypoint w : Store.data.waypoints) {
            String key = "w" + index++;
            String where = w.dimension.equals(dimension())
                    ? Math.round(Math.sqrt(client.player.blockPosition().distSqr(new BlockPos(w.x, w.y, w.z)))) + "m"
                    : w.dimension.replace("minecraft:", "");
            add(Row.entry(w.name + " [" + w.category + "]", w.on ? w.color : Ui.MUTED, where, () -> flip(key)));
            if (!expanded.contains(key)) {
                continue;
            }
            add(Row.text("X " + w.x + "  Y " + w.y + "  Z " + w.z + "  " + w.dimension, Ui.TEXT));
            add(Row.toggle(key + "on", "Show in world", Ui.TEXT, () -> w.on, () -> {
                w.on = !w.on;
                Store.markDirty();
            }).search(null));
            add(Row.field(screen, key + "n", "Name", () -> w.name, t -> {
                w.name = t;
                Store.markDirty();
            }));
            add(Row.field(screen, key + "c", "Category", () -> w.category, t -> {
                w.category = t;
                Store.markDirty();
            }));
            coordinate(key + "x", "X", w.x, v -> w.x = v);
            coordinate(key + "y", "Y", w.y, v -> w.y = v);
            coordinate(key + "z", "Z", w.z, v -> w.z = v);
            color(key + "col", "Colour", w.color, c -> {
                w.color = c;
                Store.markDirty();
            });
            List<Row.Button> buttons = new ArrayList<>();
            if (w.dimension.equals("minecraft:overworld")) {
                buttons.add(Row.button("Add Nether copy", () -> waypoint(w.name + " (Nether)", w.category,
                        "minecraft:the_nether", Math.floorDiv(w.x, 8), w.y, Math.floorDiv(w.z, 8))));
            } else if (w.dimension.equals("minecraft:the_nether")) {
                buttons.add(Row.button("Add Overworld copy", () -> waypoint(w.name + " (Overworld)", w.category,
                        "minecraft:overworld", w.x * 8, w.y, w.z * 8)));
            }
            buttons.add(new Row.Button("Delete", 0xFFEF5350, () -> {
                Store.data.waypoints.remove(w);
                expanded.remove(key);
                Store.markDirty();
            }));
            add(Row.buttons(buttons.toArray(Row.Button[]::new)));
        }
        add(Row.text("Export and import are on the Discoveries page.", Ui.MUTED));
    }

    private void coordinate(String id, String label, int value, java.util.function.IntConsumer set) {
        add(Row.field(screen, id, label, () -> String.valueOf(value), t -> {
            try {
                set.accept(Integer.parseInt(t.trim()));
                Store.markDirty();
            } catch (NumberFormatException ignored) {
                // Still typing, for example just a minus sign.
            }
        }));
    }

    private void profiles() {
        add(Row.heading("Profiles (current: " + Config.profile + ")"));
        for (String name : Config.profiles()) {
            add(Row.entry(name, name.equals(Config.profile) ? Ui.accent() : Ui.TEXT, "load", () -> {
                Config.save();
                Freecam.set(false);
                Config.load(name);
            }));
        }
        add(Row.field(screen, "profile", "New name", () -> profileName, t -> profileName = t));
        add(Row.buttons(
                Row.button("Save as new", () -> {
                    if (!profileName.isBlank()) {
                        Config.profile = Config.clean(profileName);
                        Config.save();
                        Config.load(Config.profile);
                        profileName = "";
                    }
                }),
                Row.button("Restore defaults", () -> {
                    Freecam.set(false);
                    Config.defaults();
                })));
        add(Row.text("Files are in config/clintclient/profiles.", Ui.MUTED));
    }
}
