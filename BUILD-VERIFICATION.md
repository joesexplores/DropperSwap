# DropperSwap 1.2.0 verification

Toolchain: Java 21 (Temurin 21.0.12.1), Minecraft 1.21.11, Yarn 1.21.11+build.6,
Fabric Loader 0.19.5, Fabric API 0.141.6+1.21.11, Loom 1.14.10, Gradle 9.2.1.

## Build and automated checks

The working project passed `./gradlew clean build`:

```text
> Task :verifyInventoryRouting
Inventory routing verified: 14,000 capacity/pattern cases; hotbar excluded.
BUILD SUCCESSFUL in 17s
10 actionable tasks: 10 executed
```

The exact final delivery sources were then built with `./gradlew build` in a
fresh directory with no copied project cache or build outputs:

```text
> Task :compileClientJava
> Task :compileVerificationJava
> Task :verifyInventoryRouting
Inventory routing verified: 14,000 capacity/pattern cases; hotbar excluded.
> Task :build
BUILD SUCCESSFUL in 1m 48s
9 actionable tasks: 9 executed
```

Both completed with **zero Java compilation errors**. Loom emitted its
missing-modifier remapping warning during fresh dependency setup; packaging
and compilation still completed successfully.

`verifyInventoryRouting` runs the production `InventoryRouting.reserveSlots`
method against 500 deterministic occupancy patterns at all 28 capacities (0–27),
plus an 18-stack/two-dropper reservation and a full-main-inventory/empty-hotbar
trap. It checks empty distinct main slots, never slots 0–8 or 36+, capacity
failures before mutation, and unchanged input snapshots. The verification source
is included in the project but its class is excluded from the installable jar.

## Final code and API review

- Collection reserves one dedicated empty main inventory slot per nonempty
  selected stack before clicking any slot in that dropper. Slots 9–35 in the
  generic 3x3 handler match player main inventory indices 9–35.
- Pickup/place pairs are sent back-to-back in a single client tick per opened
  dropper. No delay setting, sleeps, or per-stack wait stage remains.
- Each copied return entry retains dropper A/B, original container slot,
  dedicated main inventory slot, and exact stack data/count.
- Next R preflights remembered stacks and returns only those entries to their
  original empty dropper slots; successful entries are removed individually.
- Partial failures preserve pending returns. G cannot replace positions while
  recorded items are still pending. World changes/disconnect clear session data.
- Cleanup cursor recovery tries its source or main inventory only, never hotbar.
- JSON save/load preserves both selections and showStatusMessages. Older delay
  fields are ignored. Existing config files missing the toggle default to true.
- O's toggle updates an editable copy and takes effect only on Save. All gameplay
  messages go through one guard; false suppresses the action bar but keeps logs.
- Reviewed the pinned vanilla source previously: HandledScreens assigns the
  handler before setScreen; onInventory applies contents before the tail hook;
  close uses CloseHandledScreenC2SPacket and playerScreenHandler reset.
- Reviewed both mixins, 20-tick opening deadline, overall deadline, and finally
  cleanup for handler ownership and the running flag.
- Jar metadata, loader dependency, return-entry/routing/settings classes, and
  translated collect/return keybind were inspected in the final remapped jar.

Runtime gameplay, server correction behavior, exact collect/return actions, and
settings-button clicks were **not** live-tested for version 1.2.0. Earlier 1.1.0
startup was tested with the same Loader/Fabric API pair, but is not claimed as
runtime coverage of these changes. Read the README's session/unchanged-stack
requirements for automatic returns.

## Included artifact

`release/droppersswap-1.2.0.jar`

SHA-256: `44bd3ebc2e76d5e135745e9984e646877b71df84ca5d24aa6843c995c9566d79`
