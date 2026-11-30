package dev.droppersswap;

/** Reserves empty main inventory slots without ever choosing a hotbar slot. */
public final class InventoryRouting {
    /** Prevents creating an object because the routing calculation has no stored state. */
    private InventoryRouting() {
    }

    /** Returns enough distinct slots from 9 through 35, or fails before any item is moved. */
    public static int[] reserveSlots(boolean[] occupied, int count) {
        if (occupied.length != 36 || count < 0 || count > 27) {
            throw new IllegalArgumentException("Invalid main inventory reservation");
        }
        int[] result = new int[count];
        int found = 0;
        for (int slot = 9; slot < 36 && found < count; slot++) {
            if (!occupied[slot]) {
                result[found++] = slot;
            }
        }
        if (found != count) {
            throw new IllegalStateException("Not enough empty main inventory slots. The hotbar is never used.");
        }
        return result;
    }
}
