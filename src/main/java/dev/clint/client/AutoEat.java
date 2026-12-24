package dev.clint.client;

import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** Eats from the hotbar when hunger is low, then returns to the previous slot. */
final class AutoEat {
    /** Food with harmful or surprising effects, and food worth saving. */
    private static final Set<String> AVOID = Set.of("rotten_flesh", "spider_eye", "pufferfish",
            "poisonous_potato", "chicken", "suspicious_stew", "chorus_fruit", "golden_apple",
            "enchanted_golden_apple");

    private static boolean eating;
    private static int previousSlot;
    private static int startHunger;
    private static int ticks;

    static boolean eating() {
        return eating;
    }

    static void stop(Minecraft client) {
        if (!eating) {
            return;
        }
        eating = false;
        client.options.keyUse.setDown(false);
        if (client.player != null) {
            client.player.getInventory().setSelectedSlot(previousSlot);
        }
    }

    private static boolean food(ItemStack stack) {
        if (stack.isEmpty() || !stack.has(DataComponents.FOOD)) {
            return false;
        }
        String id = stack.getItem().toString();
        return !AVOID.contains(id.substring(id.indexOf(':') + 1));
    }

    static void tick(Minecraft client) {
        int threshold = Modules.EAT.get("below").integer();
        int hunger = client.player.getFoodData().getFoodLevel();
        if (!Modules.EAT.enabled || client.screen != null || !client.player.isAlive()) {
            stop(client);
            return;
        }
        var inventory = client.player.getInventory();
        if (eating) {
            client.options.keyUse.setDown(true);
            ticks++;
            // Hunger going up means one item was eaten; stop before a second.
            boolean finished = hunger > startHunger || ticks > 5 && !client.player.isUsingItem();
            if (finished || ticks > 60 || !food(inventory.getItem(inventory.getSelectedSlot())) && ticks < 5) {
                stop(client);
            }
            return;
        }
        if (hunger > threshold) {
            return;
        }
        for (int slot = 0; slot < 9; slot++) {
            if (food(inventory.getItem(slot))) {
                previousSlot = inventory.getSelectedSlot();
                inventory.setSelectedSlot(slot);
                eating = true;
                startHunger = hunger;
                ticks = 0;
                // Held down, otherwise the game cancels eating on the next tick.
                client.options.keyUse.setDown(true);
                client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND);
                return;
            }
        }
    }
}
