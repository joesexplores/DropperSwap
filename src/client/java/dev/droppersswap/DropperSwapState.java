package dev.droppersswap;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.screen.Generic3x3ContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Owns the selected positions and the small, entirely client-thread state machine. */
public final class DropperSwapState {
    public static boolean running;
    private static final int OPEN_TIMEOUT = 20;
    private static BlockPos dropperA;
    private static BlockPos dropperB;
    private static ClientWorld selectedWorld;
    private static boolean nextIsA = true;
    private static final Logger LOGGER = LoggerFactory.getLogger("droppersswap");
    private static final List<ReturnEntry> pendingReturns = new ArrayList<>();
    private static boolean returning;
    private static int openAge;
    private static int runAge;
    private static int dropperIndex;
    private static int movedThisRun;
    private static boolean[][] runSlots;
    private static boolean awaitingScreen;
    private static boolean contentsReady;
    private static BlockPos openingPosition;
    // An expired open can still arrive later; discard it unless the user starts a manual interaction.
    private static BlockPos abandonedOpening;
    private static ClientWorld abandonedWorld;
    private static Generic3x3ContainerScreenHandler ownedHandler;
    // The original slot is a safe cursor recovery target if a click fails mid-pair.
    private static int recoverySlot = -1;

    /** Remembers a stack's exact original dropper slot and its dedicated main inventory slot. */
    private static final class ReturnEntry {
        private final int dropper;
        private final int sourceSlot;
        private final int inventorySlot;
        private final ItemStack stack;

        /** Copies a stack so later inventory edits cannot silently change its return identity. */
        private ReturnEntry(int dropper, int sourceSlot, int inventorySlot, ItemStack stack) {
            this.dropper = dropper;
            this.sourceSlot = sourceSlot;
            this.inventorySlot = inventorySlot;
            this.stack = stack.copy();
        }
    }

    /** Prevents creating objects because there is only one active sequence. */
    private DropperSwapState() {
    }

    /** Saves A, then B, then starts a new pair with A in the current world. */
    public static void setPosition(MinecraftClient client) {
        if (running || client.player == null || client.world == null) {
            return;
        }
        if (!pendingReturns.isEmpty()) {
            message(client, "Press R to return the collected items before changing droppers.");
            return;
        }
        if (!(client.crosshairTarget instanceof BlockHitResult hit)
                || !client.world.getBlockState(hit.getBlockPos()).isOf(Blocks.DROPPER)) {
            message(client, "Look at a dropper first.");
            return;
        }
        if (selectedWorld != client.world) {
            clearPositions();
            selectedWorld = client.world;
        }
        BlockPos pos = hit.getBlockPos().toImmutable();
        if (nextIsA) {
            dropperA = pos;
            dropperB = null;
        } else {
            if (pos.equals(dropperA)) {
                message(client, "Choose a different dropper for B.");
                return;
            }
            dropperB = pos;
        }
        message(client, "Dropper " + (nextIsA ? "A" : "B") + " set at "
                + pos.getX() + " " + pos.getY() + " " + pos.getZ());
        nextIsA = !nextIsA;
    }

    /** Checks all starting conditions before sending any interaction to the server. */
    public static void start(MinecraftClient client) {
        if (running) {
            message(client, "A collect or return is already running.");
            return;
        }
        if (client.player == null || client.world == null || client.interactionManager == null) {
            return;
        }
        if (abandonedOpening != null && abandonedWorld == client.world) {
            message(client, "Previous open timed out. Right-click normally before retrying, or wait for its response.");
            return;
        }
        if (selectedWorld != client.world || dropperA == null || dropperB == null) {
            message(client, "Set both droppers with G first.");
            return;
        }
        if (client.currentScreen != null
                || client.player.currentScreenHandler != client.player.playerScreenHandler
                || !client.player.currentScreenHandler.getCursorStack().isEmpty()) {
            message(client, "Close your current inventory or container first.");
            return;
        }
        String problem = checkDropper(client, dropperA);
        if (problem == null) {
            problem = checkDropper(client, dropperB);
        }
        if (problem != null) {
            message(client, problem);
            return;
        }
        returning = !pendingReturns.isEmpty();
        if (returning) {
            // Check every remembered player slot before changing either dropper.
            for (ReturnEntry entry : pendingReturns) {
                if (!ItemStack.areEqual(client.player.getInventory().getStack(entry.inventorySlot), entry.stack)) {
                    message(client, "A collected stack moved or changed. Restore it to its original main inventory slot first.");
                    return;
                }
            }
            runSlots = new boolean[][] {new boolean[9], new boolean[9]};
            for (ReturnEntry entry : pendingReturns) {
                runSlots[entry.dropper][entry.sourceSlot] = true;
            }
        } else {
            runSlots = new boolean[][] {DropperSwapConfig.get().slotsA.clone(),
                    DropperSwapConfig.get().slotsB.clone()};
            if (!anySelected(runSlots[0]) && !anySelected(runSlots[1])) {
                message(client, "No slots selected. Press O to choose slots and Save.");
                return;
            }
        }
        dropperIndex = anySelected(runSlots[0]) ? 0 : 1;
        movedThisRun = 0;
        running = true;
        runAge = 0;
        recoverySlot = -1;
        try {
            open(client, dropperIndex == 0 ? dropperA : dropperB);
        } catch (RuntimeException exception) {
            finish(client, "Could not open dropper: " + exception.getClass().getSimpleName());
        }
    }

    /** Waits only for container packets, then sends all slot clicks together in one client tick. */
    public static void tick(MinecraftClient client) {
        if (!running) {
            if (selectedWorld != null && selectedWorld != client.world) {
                clearPositions();
            }
            return;
        }
        try {
            if (client.player == null || client.world != selectedWorld || client.interactionManager == null) {
                finish(client, "Stopped because the world or connection changed.");
                return;
            }
            if (++runAge > 60) {
                finish(client, "Operation timed out.");
                return;
            }
            if (client.currentScreen != null) {
                finish(client, "Stopped because another screen opened.");
                return;
            }
            if (ownedHandler != null && client.player.currentScreenHandler != ownedHandler) {
                finish(client, "The server closed or replaced the container.");
                return;
            }
            if (++openAge >= OPEN_TIMEOUT && (ownedHandler == null || !contentsReady)) {
                finish(client, "Container did not open with its contents within 20 ticks.");
                return;
            }
            if (ownedHandler == null || !contentsReady) {
                return;
            }
            String problem = checkDropper(client, openingPosition);
            if (problem != null) {
                finish(client, problem);
                return;
            }
            if (returning) {
                returnBatch(client);
            } else {
                collectBatch(client);
            }
            closeOwned(client);
            if (dropperIndex == 0 && anySelected(runSlots[1])) {
                dropperIndex = 1;
                open(client, dropperB);
            } else {
                finish(client, returning
                        ? "Returned " + movedThisRun + " stacks to their original slots. R collects again."
                        : "Collected " + movedThisRun + " stacks into main inventory. R returns them.");
            }
        } catch (RuntimeException exception) {
            finish(client, "Stopped: " + (exception.getMessage() == null
                    ? exception.getClass().getSimpleName() : exception.getMessage()));
        }
    }

    /** Tests whether a dropper has any selected slots, allowing either dropper to be skipped. */
    private static boolean anySelected(boolean[] slots) {
        for (boolean selected : slots) {
            if (selected) {
                return true;
            }
        }
        return false;
    }

    /** Reserves one empty main slot per selected stack, then collects the whole dropper in one tick. */
    private static void collectBatch(MinecraftClient client) {
        List<Integer> sources = new ArrayList<>();
        for (int slot = 0; slot < 9; slot++) {
            if (runSlots[dropperIndex][slot] && !ownedHandler.getSlot(slot).getStack().isEmpty()) {
                sources.add(slot);
            }
        }
        boolean[] occupied = new boolean[36];
        for (int slot = 9; slot < 36; slot++) {
            occupied[slot] = !ownedHandler.getSlot(slot).getStack().isEmpty();
        }
        // Reserving first avoids collecting half a dropper when the main inventory is full.
        int[] destinations = InventoryRouting.reserveSlots(occupied, sources.size());
        for (int i = 0; i < sources.size(); i++) {
            int source = sources.get(i);
            int destination = destinations[i];
            ItemStack stack = ownedHandler.getSlot(source).getStack().copy();
            movePair(client, source, destination, stack);
            pendingReturns.add(new ReturnEntry(dropperIndex, source, destination, stack));
            movedThisRun++;
        }
    }

    /** Checks original dropper slots before returning this dropper's remembered stacks as a batch. */
    private static void returnBatch(MinecraftClient client) {
        List<ReturnEntry> entries = new ArrayList<>();
        for (ReturnEntry entry : pendingReturns) {
            if (entry.dropper == dropperIndex) {
                if (!ownedHandler.getSlot(entry.sourceSlot).getStack().isEmpty()) {
                    throw new IllegalStateException("An original dropper slot is occupied. Clear it before pressing R again.");
                }
                if (!ItemStack.areEqual(ownedHandler.getSlot(entry.inventorySlot).getStack(), entry.stack)) {
                    throw new IllegalStateException("A collected stack moved or changed. Restore its main inventory slot first.");
                }
                entries.add(entry);
            }
        }
        for (ReturnEntry entry : entries) {
            movePair(client, entry.inventorySlot, entry.sourceSlot, entry.stack);
            pendingReturns.remove(entry);
            movedThisRun++;
        }
    }

    /** Sends two ordinary clicks back-to-back; only main inventory slots 9..35 are used. */
    private static void movePair(MinecraftClient client, int source, int destination, ItemStack expected) {
        if (!ownedHandler.getCursorStack().isEmpty()
                || !ItemStack.areEqual(ownedHandler.getSlot(source).getStack(), expected)
                || !ownedHandler.getSlot(destination).getStack().isEmpty()) {
            throw new IllegalStateException("The inventory changed before moving a stack.");
        }
        recoverySlot = source;
        client.interactionManager.clickSlot(ownedHandler.syncId, source, 0, SlotActionType.PICKUP, client.player);
        if (!ItemStack.areEqual(ownedHandler.getCursorStack(), expected)) {
            throw new IllegalStateException("The pickup did not produce the expected stack.");
        }
        client.interactionManager.clickSlot(ownedHandler.syncId, destination, 0, SlotActionType.PICKUP, client.player);
        if (!ownedHandler.getCursorStack().isEmpty()
                || !ownedHandler.getSlot(source).getStack().isEmpty()
                || !ItemStack.areEqual(ownedHandler.getSlot(destination).getStack(), expected)) {
            throw new IllegalStateException("The stack could not be placed in its reserved slot.");
        }
        recoverySlot = -1;
    }

    /** Sends a normal, sequenced right-click through Minecraft's interaction manager. */
    private static void open(MinecraftClient client, BlockPos pos) {
        String problem = checkDropper(client, pos);
        if (problem != null) {
            finish(client, problem + " Any already-carried stack stays in player inventory.");
            return;
        }
        if (client.player.isSneaking()) {
            finish(client, "Release Sneak before collecting or returning.");
            return;
        }
        openingPosition = pos;
        awaitingScreen = true;
        contentsReady = false;
        openAge = 0;
        ownedHandler = null;
        client.interactionManager.interactBlock(client.player, Hand.MAIN_HAND,
                new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false));
    }

    /** Claims only the pending 3x3 dropper screen after vanilla has installed its handler. */
    public static boolean suppressScreen(MinecraftClient client, Screen screen) {
        if (!running && abandonedOpening != null && client.world == abandonedWorld
                && client.player != null && screen instanceof HandledScreen<?> handled
                && handled.getScreenHandler() instanceof Generic3x3ContainerScreenHandler lateHandler
                && client.player.currentScreenHandler == lateHandler) {
            try {
                client.player.networkHandler.sendPacket(new CloseHandledScreenC2SPacket(lateHandler.syncId));
            } finally {
                client.player.currentScreenHandler = client.player.playerScreenHandler;
                manualInteraction();
            }
            return true;
        }
        if (!running || !awaitingScreen || client.player == null || client.world == null
                || openingPosition == null
                || !client.world.getBlockState(openingPosition).isOf(Blocks.DROPPER)) {
            return false;
        }
        if (screen instanceof HandledScreen<?> handled
                && handled.getScreenHandler() instanceof Generic3x3ContainerScreenHandler handler
                && client.player.currentScreenHandler == handler) {
            ownedHandler = handler;
            awaitingScreen = false;
            return true;
        }
        return false;
    }

    /** Marks the initial contents as ready only after vanilla has applied the matching packet. */
    public static void inventoryReceived(int syncId) {
        if (running && ownedHandler != null && ownedHandler.syncId == syncId) {
            contentsReady = true;
        }
    }

    /** Rejects missing droppers and uses eye-to-block-center distance for the 4.5-block limit. */
    private static String checkDropper(MinecraftClient client, BlockPos pos) {
        if (pos == null || client.world == null || client.player == null
                || !client.world.getBlockState(pos).isOf(Blocks.DROPPER)) {
            return "A selected dropper is no longer available.";
        }
        if (client.player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(pos)) > 4.5 * 4.5) {
            return "A selected dropper is more than 4.5 blocks away.";
        }
        return null;
    }

    /** Closes only our handler using the same packet and handler reset as vanilla. */
    private static void closeOwned(MinecraftClient client) {
        try {
            if (client.player != null && ownedHandler != null
                    && client.player.currentScreenHandler == ownedHandler) {
                try {
                    // Restore an interrupted pickup to its original slot, never into the hotbar.
                    if (!ownedHandler.getCursorStack().isEmpty() && client.interactionManager != null) {
                        if (recoverySlot >= 0 && ownedHandler.getSlot(recoverySlot).getStack().isEmpty()) {
                            client.interactionManager.clickSlot(ownedHandler.syncId, recoverySlot, 0,
                                    SlotActionType.PICKUP, client.player);
                        } else {
                            for (int i = 9; i < 36; i++) {
                                if (ownedHandler.getSlot(i).getStack().isEmpty()) {
                                    client.interactionManager.clickSlot(ownedHandler.syncId, i, 0,
                                            SlotActionType.PICKUP, client.player);
                                    break;
                                }
                            }
                        }
                    }
                } finally {
                    try {
                        client.player.networkHandler.sendPacket(
                                new CloseHandledScreenC2SPacket(ownedHandler.syncId));
                    } finally {
                        // Do not call setScreen(null): it could dismiss a newly opened unrelated screen.
                        client.player.currentScreenHandler = client.player.playerScreenHandler;
                    }
                }
            }
        } finally {
            ownedHandler = null;
            awaitingScreen = false;
            contentsReady = false;
        }
    }

    /** Releases all automation flags even if closing the connection or handler throws. */
    private static void finish(MinecraftClient client, String reason) {
        if (running && awaitingScreen && ownedHandler == null) {
            abandonedOpening = openingPosition;
            abandonedWorld = client.world;
        }
        try {
            closeOwned(client);
        } finally {
            running = false;
            runSlots = null;
            awaitingScreen = false;
            contentsReady = false;
            openingPosition = null;
            recoverySlot = -1;
            message(client, reason);
        }
    }

    /** Gives a new manual interaction priority over an expired automatic open request. */
    public static void manualInteraction() {
        abandonedOpening = null;
        abandonedWorld = null;
    }

    /** Clears positions on disconnect so coordinates cannot leak into another world. */
    public static void disconnect(MinecraftClient client) {
        try {
            finish(client, "Collection state cleared on disconnect.");
        } finally {
            clearPositions();
        }
    }

    /** Resets both saved coordinates and the alternating selection key. */
    private static void clearPositions() {
        dropperA = null;
        dropperB = null;
        selectedWorld = null;
        nextIsA = true;
        pendingReturns.clear();
        manualInteraction();
    }

    /** Shows a short local action-bar message without sending chat to the server. */
    private static void message(MinecraftClient client, String text) {
        LOGGER.info("[DropperSwap] {}", text);
        if (client.player != null && DropperSwapConfig.get().showStatusMessages) {
            client.player.sendMessage(Text.literal("[DropperSwap] " + text), true);
        }
    }
}
