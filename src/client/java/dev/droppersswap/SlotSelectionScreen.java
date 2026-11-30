package dev.droppersswap;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import java.util.Arrays;

/** Lets the player choose and save a separate 3x3 slot selection for each dropper. */
public final class SlotSelectionScreen extends Screen {
    private final boolean[] slotsA = DropperSwapConfig.get().slotsA.clone();
    private final boolean[] slotsB = DropperSwapConfig.get().slotsB.clone();
    private boolean showStatusMessages = DropperSwapConfig.get().showStatusMessages;
    private String status = "Choose slots below. Green ON slots will be collected.";

    /** Creates an editable copy so Cancel or Escape leaves the saved settings unchanged. */
    public SlotSelectionScreen() {
        super(Text.literal("DropperSwap slot selection"));
    }

    /** Builds both grids and the selection, save, and cancel controls. */
    @Override
    protected void init() {
        int top = height / 2 - 60;
        addGrid(slotsA, width / 2 - 158, top);
        addGrid(slotsB, width / 2 + 14, top);
        addDrawableChild(ButtonWidget.builder(statusLabel(), button -> {
            showStatusMessages = !showStatusMessages;
            button.setMessage(statusLabel());
        }).dimensions(width / 2 - 125, top + 108, 250, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Save"), button -> save())
                .dimensions(width / 2 - 105, top + 136, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Cancel"), button -> close())
                .dimensions(width / 2 + 5, top + 136, 100, 20).build());
    }

    /** Shows whether gameplay status messages will be displayed after saving. */
    private Text statusLabel() {
        return Text.literal("Show status messages: " + (showStatusMessages ? "ON" : "OFF"));
    }

    /** Adds nine numbered toggles and quick choices for eight, nine, or no slots. */
    private void addGrid(boolean[] slots, int left, int top) {
        for (int i = 0; i < 9; i++) {
            final int slot = i;
            addDrawableChild(ButtonWidget.builder(label(slot, slots[slot]), button -> {
                slots[slot] = !slots[slot];
                button.setMessage(label(slot, slots[slot]));
            }).dimensions(left + i % 3 * 48, top + i / 3 * 25, 46, 22).build());
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("8 slots"), button -> select(slots, 8))
                .dimensions(left, top + 80, 46, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("All 9"), button -> select(slots, 9))
                .dimensions(left + 48, top + 80, 46, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("None"), button -> select(slots, 0))
                .dimensions(left + 96, top + 80, 46, 20).build());
    }

    /** Labels each slot from 1 to 9 and makes selected slots green. */
    private Text label(int slot, boolean selected) {
        return Text.literal((slot + 1) + (selected ? " ON" : " OFF"))
                .withColor(selected ? 0x55FF55 : 0xAAAAAA);
    }

    /** Replaces a grid selection and refreshes the buttons without changing the other grid. */
    private void select(boolean[] slots, int count) {
        Arrays.fill(slots, false);
        Arrays.fill(slots, 0, count, true);
        clearAndInit();
    }

    /** Persists the choices and reports write failures without losing the editable selection. */
    private void save() {
        if (DropperSwapConfig.save(slotsA, slotsB, showStatusMessages)) {
            close();
        } else {
            status = "Could not save config/droppersswap.json. Check the game log.";
        }
    }

    /** Draws the instructions, dropper labels, and buttons. */
    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        context.fill(0, 0, width, height, 0xE0101010);
        super.render(context, mouseX, mouseY, deltaTicks);
        int top = height / 2 - 60;
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, top - 52, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal(status), width / 2, top - 36, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("Dropper A"), width / 2 - 87, top - 15, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("Dropper B"), width / 2 + 85, top - 15, 0xFFFFFFFF);
    }

    /** Keeps multiplayer and the player's world running while choosing settings. */
    @Override
    public boolean shouldPause() {
        return false;
    }
}
