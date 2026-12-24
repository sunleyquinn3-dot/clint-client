package dev.clint.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public final class ClintClient implements ClientModInitializer {
    static KeyMapping openKey;
    private static final Set<String> held = new HashSet<>();
    private static Object lastLevel, lastPlayer;
    private static int ticks;
    private static int errors;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("clintclient", "main"));
        openKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.clintclient.open_menu",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));
        Config.loadActive();

        ClientTickEvents.END_CLIENT_TICK.register(ClintClient::tick);
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> Scanner.chunkLoaded(chunk.getPos()));
        ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> Scanner.chunkUnloaded(chunk.getPos()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(ClintClient::leave));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            Freecam.set(false);
            Config.save();
            Store.saveIfDirty();
        });
        WorldRenderEvents.END_EXTRACTION.register(context -> guard("tracers", () -> Draw.frame(Minecraft.getInstance())));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("clintclient", "popups"), (graphics, delta) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player != null) {
                guard("popups", () -> {
                    Inspector.render(client, graphics);
                    Notify.render(client, graphics);
                });
            }
        });
    }

    /** One failing feature is logged and skipped; it never takes the game down. */
    private static void guard(String part, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            if (errors++ < 20) {
                Config.LOG.error("Clint Client error in {}", part, e);
            }
        }
    }

    private static void leave() {
        Freecam.set(false);
        Store.close();
        resetWorldState();
        Notify.clear();
        Inspector.clear();
        lastLevel = null;
    }

    private static void resetWorldState() {
        Scanner.clear();
        Finders.clear();
        SpotFinder.clear();
        Builder.reset();
        Builder.stop(Minecraft.getInstance());
        AutoEat.stop(Minecraft.getInstance());
        Modules.BUILDER.enabled = false;
        Digger.reset();
        Draw.clear();
        Radar.clear();
    }

    private static String worldKey(Minecraft client) {
        if (client.getSingleplayerServer() != null) {
            return "sp_" + Config.clean(client.getSingleplayerServer().getWorldData().getLevelName());
        }
        return client.getCurrentServer() != null ? "mp_" + Config.clean(client.getCurrentServer().ip) : "unknown";
    }

    private static void tick(Minecraft client) {
        while (openKey.consumeClick()) {
            if (client.screen == null) {
                client.setScreen(new ClintMenuScreen());
            }
        }
        if (++ticks % 100 == 0) {
            Config.saveIfDirty();
            Store.saveIfDirty();
        }
        if (client.level == null || client.player == null) {
            return;
        }
        guard("world", () -> {
            if (client.level != lastLevel) {
                Freecam.set(false);
                resetWorldState();
                Inspector.clear();
                lastLevel = client.level;
                Store.open(worldKey(client));
                Scanner.reconfigure();
            }
            if (client.player != lastPlayer) {
                Freecam.set(false);
                lastPlayer = client.player;
            }
        });
        guard("keys", () -> keys(client));
        guard("scanner", () -> {
            Scanner.reconfigure();
            Scanner.tick(client);
        });
        guard("finders", () -> Finders.tick(client));
        guard("spots", () -> SpotFinder.tick(client));
        guard("eat", () -> AutoEat.tick(client));
        guard("builder", () -> Builder.tick(client));
        guard("digger", () -> Digger.tick(client));
        guard("freecam", () -> Freecam.tick(client));
        guard("radar", () -> Radar.tick(client));
        guard("inspector", () -> Inspector.tick(client));
        guard("draw", () -> Draw.tick(client));
    }

    private static void keys(Minecraft client) {
        for (Module module : Modules.ALL) {
            boolean down = module.key >= 0 && InputConstants.isKeyDown(client.getWindow(), module.key);
            if (!down) {
                held.remove(module.id);
            } else if (held.add(module.id) && client.screen == null) {
                toggle(module);
            }
        }
    }

    static void toggle(Module module) {
        if (!module.toggleable) {
            return;
        }
        if (module == Modules.FREECAM) {
            Freecam.set(!module.enabled);
        } else {
            module.enabled = !module.enabled;
            Config.markDirty();
        }
    }
}
