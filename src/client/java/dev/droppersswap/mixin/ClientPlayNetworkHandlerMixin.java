package dev.droppersswap.mixin;

import dev.droppersswap.DropperSwapState;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.InventoryS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Watches the completed inventory update so an unopened, empty local handler is never clicked. */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
    /** Runs on the client thread after vanilla applies the server's complete container contents. */
    @Inject(method = "onInventory", at = @At("TAIL"))
    private void droppersswap$inventoryReady(InventoryS2CPacket packet, CallbackInfo ci) {
        DropperSwapState.inventoryReceived(packet.syncId());
    }
}
