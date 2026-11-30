package dev.droppersswap;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/** Registers the client controls and lets the state machine run once per tick. */
public final class DropperSwapClient implements ClientModInitializer {
    private KeyBinding runKey;
    private KeyBinding positionKey;
    private KeyBinding settingsKey;

    /** Creates both controls and registers tick and disconnect callbacks. */
    @Override
    public void onInitializeClient() {
        DropperSwapConfig.load();
        KeyBinding.Category category = KeyBinding.Category.create(
                Identifier.of("droppersswap", "controls"));
        runKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.droppersswap.run", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, category));
        positionKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.droppersswap.set_position", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, category));
        settingsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.droppersswap.settings", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_O, category));
        ClientTickEvents.END_CLIENT_TICK.register(this::endTick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> DropperSwapState.disconnect(client));
    }

    /** Consumes key presses and advances the automated sequence without sleeping. */
    private void endTick(MinecraftClient client) {
        while (settingsKey.wasPressed()) {
            if (client.currentScreen == null && !DropperSwapState.running) {
                client.setScreen(new SlotSelectionScreen());
            }
        }
        while (positionKey.wasPressed()) {
            if (client.currentScreen == null) {
                DropperSwapState.setPosition(client);
            }
        }
        while (runKey.wasPressed()) {
            if (client.currentScreen == null) {
                DropperSwapState.start(client);
            }
        }
        DropperSwapState.tick(client);
    }
}
