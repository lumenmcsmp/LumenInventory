# LumenInventory

![LumenInventory](docs/thumbnail.png)

**Report issues to:** https://github.com/lumenmcsmp/LumenInventory/issues

Inventory tools in one Fabric mod for Minecraft **26.3** (Java 25). Install it on the server; the client part is optional and adds
buttons, keys, slot locks and screens. Every part can be switched off.

It replaces **LumenTidyUp, LumenStashRange, LumenAutoShulker, LumenChestToShulker, LumenOneClickCrafting and LumenChestTracker** (and
their older names). Remove those jars: the game refuses to start with both.

## What it does

### Sorting and slot locks (`/lumentidyup`)
- Sort, fill stacks, restock and transfer on the open window, done by the server in one packet and rolled back if item totals do not
  add up. Without the mod on the server the client falls back to click packets.
- Sort orders (creative, quantity, A-Z, id, custom `item:`/`tag:`/`mod:` rules), middle click, per-menu policies and ignored slots.
- Loose items join shulkers that already hold them; shulkers are never emptied (opt-in exception: fill/restock from the container's
  shulkers). "Inventory to shulkers" button.
- Slot locks (hold the lock key and click, or Alt+click in your inventory). Every module respects them.
- LumenBackpacks: works on the whole backpack storage.
- Traveler's Backpack: only its sortable storage slots.
- `/lumentidyup sort|fill|restock|transfer` for players without the client mod; `/lumentidyup admin reload|show|enabled|cooldown|backpackrefill`.

### Quick stack and restock (`/lumenquickstack`, `/lumenrestock`, `/lumenstashrange`)
- One key moves your items into the nearby containers that already hold them, or brings items back (`TOP_UP`, `FILL`, `TAKE_ALL`).
- It also stores what your **backpack** holds: loose items and the contents of the shulker boxes in it (on by default, `ignoreBackpackByDefault` in `stashrange.json` flips the default; per player in the options
  screen or `/lumenquickstack backpack true|false`). Backpack tool, upgrade and ability slots are never touched, nor a backpack in a
  locked slot. The shulker boxes in your **inventory** are not emptied unless you ask (`/lumenquickstack shulkers true`).
- The inventory panel button can be hidden in the client options ("Show the panel button").
- Items stay **in shulker boxes** when they can: first the boxes in the container that already hold the item, then the empty boxes
  already there (one is taken off a stack of empties only if a slot is free), then loose slots. Unstackable things never open a new
  box. A box of yours with a single item completes the matching one and goes in whole; emptied, you keep it. A mixed box is shared
  out and keeps what has no home. Your empty boxes are never given away.
- **Chest assignments**, "this item goes in this chest": a chest, double chest, barrel or placed shulker box can have items, an
  icon and a name, either **global** (shared, anyone who can open it may edit) or **personal** (yours; it replaces the global rule
  for that item, for you). An assigned item goes **only** to its chests: if they are full, out of range or gone it stays with you
  and you are told. Items without an assignment behave as before; restock, AutoRestock and the chest search are not restricted.
  - With the mod on the client: a button on the chest window opens the editor (needs LumenUI) and the icon and name show above
    the window; the chest search shows the name.
  - Without it, looking at the chest: `/lumenstashrange assign personal|global <item>|hand|contents`, `unassign ... <item>|all`,
    `icon ... <item>|hand|clear`, `name ... <text>|clear`, `/lumenstashrange list`, and `/lumenstashrange remove personal|global <x y z>`.
  - Assignments go by item id (not enchantments or potion type). Stored in the world, `lumeninventory/assignments.json`. A chest
    that is destroyed keeps its rules, marked as gone, until removed. Server switch `assignments`. [API for other mods](docs/API.md).
- **Unload button**: empties up to 2 full shulkers of your inventory into the open **placed** chest, double chest, barrel or shulker
  box (not ender chests, backpacks or minecarts). Hidden by default with LumenUI ("Screen buttons").

### Auto shulker (`/lumenautoshulker`)
- When your inventory is full, pickups and shift-click leftovers go into shulkers: those in your inventory and those inside your
  **worn or carried** backpack. "Always" mode and an allow/deny item filter.
- With a **stack of empty shulkers** (LumenStackableShulkers) one box is taken off when a slot is free for it: in "always" mode any
  free main-inventory slot, otherwise when the items were about to take your last empty slot. Server option `peelStacks`.

### Chests into shulkers (`/lumenchesttoshulker`)
- Moves the contents of nearby chests into your shulkers (inventory and backpack), one item per box, by category or mixed, in
  time-limited batches, with include/exclude filters.

### AutoRestock (`/lumenautorestock`)
- When the last item of a hotbar slot is used (block placed, food eaten, potion drunk or thrown, tool broken) it is refilled from your
  inventory, the shulker boxes in it, your backpack and the shulker boxes in the backpack, in the order you choose. **This is the one
  place where the mod takes things out of shulker boxes on its own.**
- Optional: the off hand, and topping up when a stack drops to a threshold. Switches for tools (same item only), food, blocks, potions
  (stacked ones too) and everything else, plus items never restocked. The empty bottle or bowl is moved aside; with no room for it,
  nothing happens. Locked slots are neither refilled nor taken from. Moving or dropping an item is not using it.
- Without the client mod: the server's settings, changed per player with `/lumenautorestock on|off`, `offhand true|false`,
  `tools true|false`, `threshold <n>`. Operators: `/lumenautorestock reload`.

Totems are never restocked (the backpack's totem power already fills the off hand).

### Shulker pick for Litematica (Easy Place and Pick Block)
- With **Litematica** on the client and LumenInventory on the server, Easy Place (and the schematic Pick Block key) brings the block it needs
  out of your shulker boxes when no loose copy is left: one stack lands in a hotbar slot, the boxes keep the rest and are never emptied or
  moved. Sources, in order: shulkers in the inventory, the backpack's loose items, shulkers in the backpack.
- The hotbar slot is the one Litematica would pick (its "pick block slots" setting). Whatever was in it goes to the inventory; with no room
  for it nothing moves and you get an action bar message. A locked slot, or a locked shulker box, is never used.
- Replaces Litematica's `pickBlockShulkers` (which lifts the whole box into your hand); with this module on, that option is not needed.
- Without Litematica the client part does not exist (the mixin is only applied when it is installed). Config: `shulkerpick-server.json`
  (`enabled`, `sources`, `cooldownTicks`) and, per player, `shulkerpick-client.json` (`enabled`).

### Crafting from shulkers (`/lumencraft`)
- Click a recipe in the recipe book (crafting table or the 2x2 grid) and missing ingredients come from the shulker boxes in your
  inventory, your backpack and its shulkers. At a crafting table, if you turn it on, also from containers within quick stack range
  (same container types, blacklist and permissions; unopened loot chests are never touched). The server moves them straight into the
  grid, so no free slot is needed. Closing the window returns the grid as usual: to your inventory, or dropped at your feet.
- Never used: locked slots, backpacks, mirrors, power items, filled containers or bundles, and any item with custom data of its own
  (LumenOwnership's owner tag is fine). Also applies to the inventory: a Magic Mirror is not spent as a compass.
- With the mod on the client those recipes show as craftable, and one click crafting uses them.
- Without it the book cannot know about your shulkers: the recipe looks red but clicking it works. Vanilla ignores a second click on
  the same red recipe, so click another recipe in between, or Shift-click the first time to bring a whole stack. With "show only
  craftable" on, those recipes are hidden.
- `/lumencraft on|off`, `containers true|false` (off by default). Operators: `/lumencraft reload`.

### One click crafting (client)
- Click a recipe in the recipe book or the stonecutter and the result goes to your inventory. Shift for a stack, the drop key to throw
  it, hold the click to repeat, and the book keeps its layout while you click. By default only right click acts (left click can be
  enabled). Optional keys: toggle (hold) and repeat last. On the stonecutter a plain click cuts one, Shift a whole stack, and clicking
  the already selected recipe works. After cutting, the input is refilled with a full stack of the same item. Ingredients are never taken from locked slots.

### Chest search (client)
- Remembers what is in the chests, barrels and placed shulker boxes you open and lets you search for an item, with an outline through
  walls that blinks slowly (15 s by default, configurable). Key (unbound) or the **Find** button. The search screen needs LumenUI. Data per world or server in
  `config/lumeninventory/chesttracker/`.
- Optional, off by default: also search the shared warehouse of a LumenMC panel with a personal `slc_...` token (read only; the
  address must be https or local; the token is stored in plain text in `chesttracker.json`).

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
| `stashrange.json` | server | `enabled`, `commands`, `stackBackpack`, `stackInventoryShulkers`, `shulkerExtract`, `fillEmptyShulkers`, `assignments` |
| `autoshulker-server.json` | server | `enabled`, `autoPickup`, `shiftClick`, `useBackpackShulkers`, `peelStacks` |
| `chesttoshulker.json` | server | `enabled`, `useBackpackShulkers` |
| `restock-server.json` | server | `enabled`, `sources`, `excludedItems`, and the defaults for players without the mod |
| `craft-server.json` | server | `enabled`, `inventoryShulkers`, `backpack`, `backpackShulkers`, `containers`, `excludedItems` |
| `tidyup-client.json`, `tidyup-locks.json` | client | |
| `stashrange-client.json`, `autoshulker-client.json`, `chesttoshulker-client.json` | client | |
| `restock-client.json`, `craft-client.json` | client | `enabled` |
| `oneclick.json`, `chesttracker.json` | client | `enabled` |

On the first start the files of the old mods are **copied** here (newest name first: `lumen*`, then the original one). The old files
are never changed. Slot locks, filters, button positions and key bindings carry over. A broken file is never overwritten.

## Network
Channels are `lumeninventory:*_v1` and are only used with clients that have the mod. Old clients of the replaced mods stay inert.

## Code layout
`core/` is shared: shulker helpers, special items, the single LumenBackpacks bridge, and `core/source/ItemSources` (inventory,
inventory shulkers, backpacks, backpack shulkers, containers in range). Each module lives in its own package (`tidyup/`, `stash/`,
`autoshulker/`, `chest/`, `restock/`, `craft/`, `oneclick/`, `tracker/`) with its own `init()`.

## Build and test
Put `lumenui-0.4.0+26.3.jar`, `lumenbackpacks-0.13.0+26.3.jar`, `lumenstackableshulkers-0.2.4+26.3.jar` and `lumenstackablepotions-0.1.0+26.3.jar` in `libs/` (not committed).

```
./gradlew build            # jar in build/libs, runs the JUnit tests
./gradlew runServerTest    # headless dedicated servers, one per suite (port 25870, -Pservertest.port=N)
```

## Credits
Independent, from-scratch implementations inspired by ClientSort and ItemLocks (sorting), stack-to-nearby-chests (quick stack) and
Auto Shulker Inventory Loader (MIT, Dennis_thegamer). No code is copied from them. The chest search is inspired by ChestTracker by
ponuing (MIT). The one click crafting module is derived from [OneClickCrafting](https://github.com/BreadMoirai/OneClickCrafting) by
BreadMoirai (MIT, notice in `LICENSE`).

MIT licensed.
