package dev.droppersswap.mixin;

import dev.droppersswap.DropperSwapState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides only the dropper screen claimed by the current automatic interaction. */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    /** Cancels rendering the screen while preserving vanilla's already-installed handler. */
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void droppersswap$hideOwnedScreen(Screen screen, CallbackInfo ci) {
        if (DropperSwapState.suppressScreen((MinecraftClient) (Object) this, screen)) {
            ci.cancel();
        }
    }

    /** Prevents a held use key from opening a second container during our pending request. */
    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void droppersswap$pauseManualUse(CallbackInfo ci) {
        if (DropperSwapState.running) {
            ci.cancel();
        } else {
            DropperSwapState.manualInteraction();
        }
    }
}
