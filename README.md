# LumenInventory

![LumenInventory](docs/thumbnail.png)

**Report issues to:** https://github.com/lumenmcsmp/LumenInventory/issues

Inventory tools in one Fabric mod for Minecraft **26.3** (Java 25). Install it on the server; the client part is optional and adds
buttons, keys, slot locks and screens. Every part can be switched off.

It replaces **LumenTidyUp, LumenStashRange, LumenAutoShulker and LumenChestToShulker** (and their older names). Remove those jars:
the game refuses to start with both.

## What it does

### Sorting and slot locks (`/tidyup`)
- Sort, fill stacks, restock and transfer on the open window, done by the server in one packet and rolled back if item totals do not
  add up. Without the mod on the server the client falls back to click packets.
- Sort orders (creative, quantity, A-Z, id, custom `item:`/`tag:`/`mod:` rules), middle click, per-menu policies and ignored slots.
- Loose items join shulkers that already hold them; shulkers are never emptied (opt-in exception: fill/restock from the container's
  shulkers). "Inventory to shulkers" button.
- Slot locks (hold the lock key and click, or Alt+click in your inventory). Every module respects them.
- LumenBackpacks: works on the whole backpack storage; the hotbar refills from backpacks and their shulkers.
- Traveler's Backpack: only its sortable storage slots.
- `/tidyup sort|fill|restock|transfer` for players without the client mod; `/tidyup admin reload|show|enabled|cooldown|backpackrefill`.

### Quick stack and restock (`/quickstack`, `/restock`, `/stashrange`)
- One key moves your items into the nearby containers that already hold them, or brings items back (`TOP_UP`, `FILL`, `TAKE_ALL`).
- **Unload button**: empties up to 2 full shulkers of your inventory into the open **placed** chest, double chest, barrel or shulker
  box (not ender chests, backpacks or minecarts). Hidden by default with LumenUI ("Screen buttons").

### Auto shulker (`/autoshulker`)
- When your inventory is full, pickups and shift-click leftovers go into shulkers: those in your inventory and those inside your
  **worn or carried** backpack. "Always" mode and an allow/deny item filter.
- With a **stack of empty shulkers** (LumenStackableShulkers) one box is taken off when a slot is free for it: in "always" mode any
  free main-inventory slot, otherwise when the items were about to take your last empty slot. Server option `peelStacks`.

### Chests into shulkers (`/lumenchesttoshulker`)
- Moves the contents of nearby chests into your shulkers (inventory and backpack), one item per box, by category or mixed, in
  time-limited batches, with include/exclude filters.

Always: nothing is lost or duplicated; LumenBackpacks backpacks are never put inside anything and you never get a second one;
LumenMirror and backpack upgrade items are never mistaken for the vanilla item they are made of; a tool lent by the backpack's
AutoSwitch is returned before items move. All keys are unbound by default (Controls, "LumenInventory").

## Optional companions
- [LumenUI](https://github.com/lumenmcsmp/LumenUI) 0.3.0+ (client): options screens, panels, movable buttons. Mod Menu opens them.
- [LumenBackpacks](https://github.com/lumenmcsmp/LumenBackpacks) **0.6.0+**.
- Easy Shulker Boxes, LumenStackableShulkers.

## Config: `config/lumeninventory/`
| File | Side | Off switch |
| --- | --- | --- |
| `tidyup-server.json` | server | `enabled` (also `backpackRefill`, `blockedMenus`) |
| `stashrange.json` | server | `enabled`, `commands` |
| `autoshulker-server.json` | server | `enabled`, `autoPickup`, `shiftClick`, `useBackpackShulkers`, `peelStacks` |
| `chesttoshulker.json` | server | `enabled`, `useBackpackShulkers` |
| `tidyup-client.json`, `tidyup-locks.json` | client | |
| `stashrange-client.json`, `autoshulker-client.json`, `chesttoshulker-client.json` | client | |

On the first start the files of the old mods are **copied** here (newest name first: `lumen*`, then the original one). The old files
are never changed. Slot locks, filters, button positions and key bindings carry over. A broken file is never overwritten.

## Network
Channels are `lumeninventory:*_v1` and are only used with clients that have the mod. Old clients of the replaced mods stay inert.

## Code layout
`core/` is shared: shulker helpers, special items, the single LumenBackpacks bridge, and `core/source/ItemSources` (inventory,
inventory shulkers, backpacks, backpack shulkers, containers in range). Each module lives in its own package (`tidyup/`, `stash/`,
`autoshulker/`, `chest/`) with its own `init()`.

## Build and test
Put `lumenui-0.3.0+26.3.jar`, `lumenbackpacks-0.6.0+26.3.jar` and `lumenstackableshulkers-0.2.2+26.3.jar` in `libs/` (not committed).

```
./gradlew build            # jar in build/libs, runs the JUnit tests
./gradlew runServerTest    # four headless dedicated servers, one per module (port 25870, -Pservertest.port=N)
```

## Credits
Independent, from-scratch implementations inspired by ClientSort and ItemLocks (sorting), stack-to-nearby-chests (quick stack) and
Auto Shulker Inventory Loader (MIT, Dennis_thegamer). No code is copied from them.

MIT licensed.
