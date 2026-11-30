# DropperSwap 1.2.0

Client-only Fabric mod for Minecraft **1.21.11**, Java **21**, and Fabric Loader
**0.19.5**. Mod ID: `droppersswap`.

Press R to collect selected slots from both droppers into the main inventory.
Press R again to return those same stacks to their original dropper slots.
All clicks for each dropper are sent together, with no artificial step delays.
The hotbar is never used for collection or return.

## Install

Install Fabric Loader 0.19.5 for Minecraft 1.21.11 and Fabric API
0.141.6+1.21.11. Remove the previous DropperSwap jar from the instance's `mods`
folder and put `release/droppersswap-1.2.0.jar` there instead. Install only one
DropperSwap jar. Launch with Java 21. No server-side installation is needed.

## Controls

- **G — Set Dropper Position:** look at a dropper and press G for A, then look at
  another dropper and press G for B. The next press starts a new pair at A.
- **O — Choose Dropper Slots:** choose ON/OFF slots in separate grids for A and B,
  then click **Save**. `8 slots`, `All 9`, and `None` provide quick selections.
- **R — Collect / Return Dropper Items:** collect on the first press, return on
  the second, then repeat. Empty selected slots are skipped.

Both droppers must be saved and within 4.5 blocks, measured from your eyes to each
block's center. Close other screens and release Sneak before using R. You can
change keys under Options > Controls > Key Binds > DropperSwap.

Slot labels follow the dropper's physical grid:

```text
1 2 3
4 5 6
7 8 9
```

By default, slots 1–8 are selected and bottom-right slot 9 is left alone. Any
combination, including all nine, can be saved for each dropper independently.
A dropper with `None` selected is skipped, although both positions must be set.

## Hide the on-screen text

Press **O**, click **Show status messages: ON** to change it to **OFF**, then
click **Save**. This hides all DropperSwap action-bar text: position confirmations,
completion messages, and errors. It does not affect other mods' or Minecraft's
messages. The visible O settings screen remains available so you can turn text
back on. Status and error details still go to the game log for troubleshooting.

Cancel or Escape discards settings edits. The setting defaults to ON and persists
between Minecraft launches.

## Main inventory and exact return

Collection fills empty slots in the **three main inventory rows**, left to right,
top to bottom. It never places collected items in the nine-slot hotbar. Each
collected stack gets its own empty main inventory slot. It is intentionally kept
separate from existing stacks so its original dropper and slot can be remembered
without mixing quantities from different sources.

Leave one empty main inventory slot per nonempty selected dropper slot: up to
16 empty slots for the default selections, or 18 for two full nine-slot droppers.
An entire stack is moved from each selected slot. Items already in your inventory
are left alone. Empty hotbar slots do not count as available collection space.

After collecting, leave those stacks in the assigned main inventory slots, with
the same counts and item data. Do not use, merge, move, or drop them if you want
the next R press to return them. If a stack changed, restore it to its assigned
main inventory slot first. Return checks the remembered stacks and requires each
original dropper slot to be empty. It never intentionally replaces an occupied
original slot. Press G cannot change the droppers while returns are pending.
Changing saved slot selections with O affects the next collection; it does not
change where previously collected items return.

If a run fails after moving some stacks, the next R returns only the recorded
stacks still pending. Successfully returned stacks are removed from that list,
so retrying does not return them twice. If A succeeds but B runs out of inventory
space, A's collected stacks can still be returned with R.

Positions and return records last for the current world session. **Return items
before disconnecting, changing dimensions, or restarting Minecraft** if you want
an automatic return. Collected items remain real player inventory items after
those events, but the session's original-slot records are cleared. Slot choices
and the text toggle stay saved across launches.

## Speed and server handling

There is no delay setting in this version. All selected stacks in one dropper
are moved using back-to-back vanilla pickup/place click packets in one client
tick after its contents arrive. Each dropper still needs a real server open and
initial inventory response. Two server-owned containers cannot be opened and
handled simultaneously. This is as fast as the client sequence can be sent;
network latency and server processing still apply.

Container screens are hidden while the mod's request is active. Normal gameplay
screens remain usable when idle. The use key is ignored briefly while collecting
or returning, and opening another screen stops the operation.

The mod stops on missing positions, excess distance, unavailable blocks, changed
handlers/stacks, occupied return destinations, or insufficient empty main slots.
Each dropper's opening and initial contents have a 20-client-tick deadline;
an overall 60-tick deadline guarantees cleanup. Every exit resets the running
flag and restores the player handler through `finally` blocks.

If a pickup fails between its two clicks, cleanup tries to return the cursor to
its source before closing. The server's normal close behavior handles any
remaining cursor item. Avoid concurrently changing inventories or dropper contents.

An expired automatic opening is remembered so a late response can be closed
without showing it. A manual right-click clears that record and takes priority.
If a response never arrives, right-click normally once before trying R again.
Vanilla open-screen packets contain no block position, so a late response racing
a new manual interaction cannot be attributed perfectly. Concurrent 3x3 openings
from other mods are outside the supported usage.

Clicks use vanilla client prediction and server correction. Completion means the
client sequence finished; a server plugin may reject or correct it later. The
mod does not bypass locks, server permissions, reach rules, or packet limits.

## Saved config

Settings are in your Minecraft instance's `config/droppersswap.json`:

```json
{
  "slotsA": [true, true, true, true, true, true, true, true, false],
  "slotsB": [true, true, true, true, true, true, true, true, false],
  "showStatusMessages": true
}
```

Older 1.1.0 files retain both selections. The obsolete `delayTicks` value is
ignored, and messages default to visible until you save the new text toggle.
Invalid files are preserved and defaults are used; saving replaces the file with
valid settings. Close Minecraft before editing JSON manually.

## Build on macOS

Install JDK 21, unzip the project, and open Terminal in the `DropperSwap` folder:

```sh
chmod +x gradlew
./gradlew build
```

If another Java version is selected:

```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
./gradlew build
```

The first build needs internet access. A separate Gradle installation is not
required. The installable result is `build/libs/droppersswap-1.2.0.jar`.
The `-sources.jar` is not for installation. A prebuilt jar is in `release/`.
`./gradlew runClient` launches a development client.

`./gradlew build` also runs `verifyInventoryRouting`: 14,000 capacity/occupied-slot
cases verify that reservations stay in main inventory, are distinct and empty,
and fail when only hotbar space is available. The verification is separate from
the shipped mod classes.

Pinned versions: Minecraft 1.21.11, Yarn 1.21.11+build.6, Fabric Loader 0.19.5,
Fabric API 0.141.6+1.21.11, Loom 1.14.10, Gradle 9.2.1, Java 21.

## Code guide

- `DropperSwapClient` registers controls and the end-of-client-tick callback.
- `DropperSwapConfig` saves both slot selections and the text toggle as JSON.
- `SlotSelectionScreen` provides O's ordinary, intentionally visible settings UI.
- `InventoryRouting` reserves empty main inventory slots 9–35 only.
- `DropperSwapState` batches clicks, remembers per-stack original slots, and waits
  for server container packets without threads or sleeps.
- `MinecraftClientMixin` cancels only an expected automatic 3x3 screen after vanilla
  has assigned `player.currentScreenHandler`, preserving click handling.
- `ClientPlayNetworkHandlerMixin` marks contents ready after vanilla applies them.

All declared Java classes and methods have plain-English comments. Source/API
references and the original template are from Fabric:

- https://fabricmc.net/develop/
- https://fabricmc.net/develop/template/
- https://github.com/FabricMC/fabric-example-mod/tree/1.21.11
- https://maven.fabricmc.net/docs/yarn-1.21.11+build.6/

Loom and Gradle are pinned to Java-21-compatible releases rather than a moving
snapshot. See `BUILD-VERIFICATION.md` for checks actually performed.

## Assumptions

- Whole stacks are collected into dedicated empty main inventory slots.
- Stacks remain unchanged in those slots until returned in the same world session.
- Original dropper slots stay empty until return, and server interaction is allowed.
- “Instant” means no artificial delays; server open/contents responses are required.
- Hiding text affects DropperSwap gameplay messages, not the settings screen.
