package dev.droppersswap;

import java.util.Arrays;
import java.util.Random;

/** Checks the actual main-inventory routing code without needing to launch Minecraft. */
public final class InventoryRoutingVerification {
    /** Prevents creating an object because this verification is run from its main method. */
    private InventoryRoutingVerification() {
    }

    /** Verifies all capacity boundaries and many occupied-slot patterns, including hotbar traps. */
    public static void main(String[] args) {
        boolean[] allEmpty = new boolean[36];
        require(Arrays.equals(InventoryRouting.reserveSlots(allEmpty, 18),
                new int[] {9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26}),
                "Two full droppers must route to main inventory rather than the hotbar");
        boolean[] onlyHotbarEmpty = new boolean[36];
        Arrays.fill(onlyHotbarEmpty, 9, 36, true);
        expectFull(onlyHotbarEmpty, 1);
        require(InventoryRouting.reserveSlots(onlyHotbarEmpty, 0).length == 0,
                "An empty dropper needs no inventory space");
        Random random = new Random(1200);
        for (int trial = 0; trial < 500; trial++) {
            boolean[] occupied = new boolean[36];
            int free = 0;
            for (int i = 0; i < 36; i++) {
                occupied[i] = random.nextBoolean();
                if (i >= 9 && !occupied[i]) {
                    free++;
                }
            }
            boolean[] before = occupied.clone();
            for (int count = 0; count <= 27; count++) {
                if (count > free) {
                    expectFull(occupied, count);
                } else {
                    int[] reserved = InventoryRouting.reserveSlots(occupied, count);
                    require(reserved.length == count, "Every selected stack needs its own reserved slot");
                    int previous = 8;
                    for (int slot : reserved) {
                        require(slot > previous && slot < 36 && !occupied[slot],
                                "Reservations must be distinct, empty, and outside the hotbar");
                        previous = slot;
                    }
                }
                require(Arrays.equals(before, occupied), "Planning must never change the inventory snapshot");
            }
        }
        System.out.println("Inventory routing verified: 14,000 capacity/pattern cases; hotbar excluded.");
    }

    /** Confirms insufficient main-inventory space fails even if hotbar space is available. */
    private static void expectFull(boolean[] occupied, int count) {
        try {
            InventoryRouting.reserveSlots(occupied, count);
        } catch (IllegalStateException expected) {
            return;
        }
        throw new AssertionError("Expected insufficient main inventory space");
    }

    /** Fails the build immediately if a routing guarantee is broken. */
    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
