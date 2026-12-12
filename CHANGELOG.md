# Changelog

## 0.7.0
- Commands: everything the mod offers now hangs from the single `/lumen` root (see the table in LumenMC `docs/COMANDOS.md`). The old `/lumen*` roots are gone, with no aliases.

## 0.6.1
- Fixed (chest search): a shulker box with items is now listed by the items inside it (not as "Shulker Box"), and empty shulker boxes are listed as shulker boxes, so you can find them.

## 0.6.0
- Chest editor: a **Set as warehouse mailbox** button makes that chest the warehouse mailbox of the LumenMC server mod (any player; it sends `/lumenmailbox set x y z`).

## 0.5.1
- Fixed (chest search): remembered chests could vanish. The "forget broken chests" sweep now only looks at blocks within 64 blocks of you, waits 10 s after you enter a world or dimension, and needs the block to be missing on 3 sweeps in a row, with something solid next to it (empty air around it looks like a chunk that has not arrived), before forgetting anything; each forgotten chest is logged. A copy of the memory file (`.json.bak`) is kept every time you join.

## 0.5.0
- Every command now starts with `/lumen` (see the README); the old short names and aliases were removed.

## 0.4.0
- New: shulker pick for Litematica. When Easy Place or the schematic Pick Block key needs a block that has no loose copy in your inventory, the server brings one stack out of the shulker boxes in your inventory, your backpack and the shulker boxes in it into the hotbar slot Litematica picks. Only applied when Litematica is installed (a mixin plugin); no new dependency. Server file `shulkerpick-server.json`, client file `shulkerpick-client.json`. Messages in English and Spanish.
- Tests: a new `shulkerpick` server suite (stack, top-up, displaced item, no room, locks, backpack, cooldown, switch).

## 0.3.6
- Fixed (server hang risk): finding the chests around you (quick stack, restock, crafting from containers) read the other half of a double chest without checking its chunk. If that half sat in a chunk that was not loaded yet, the read loaded the chunk on the server thread, which can deadlock the tick while neighbouring chunks are generating. A double chest whose other half is not loaded is now skipped, and nothing is ever loaded.
- Fixed: a modified client could make the server rewrite `stash-players.json` on every options packet; it is now written only when the choice really changes.
- Safer: the organize settings `scanBlocksPerTick`, `maxStacksPerTick` and `maxMicrosPerTick` now have an upper bound (32768, 4096, 20000 us), so a typo in the file cannot freeze a tick.
- Tests: a server test with a double chest at the edge of the loaded area (the neighbouring chunk must stay unloaded), and a config bound test.

## 0.3.5
- Tests and build target LumenBackpacks 0.14.0 (powers are switches, the power gems are gone): the test fixtures that used a gem now use a plain item or the AutoSwitch switch. No change in the mod itself.

## 0.3.4
- Fixed the organize panel's **Start button staying grey**: it was switched off by (a) the last "moving" report of a run that never got a
  final one (disconnect, server restart, crash) and (b) a saved include/exclude filter naming an item of a mod not installed here. Now a
  "moving" report counts only while fresh (10 s), it is forgotten on joining or leaving a server, and an unknown id of another mod is
  only a warning (typos in `minecraft:` ids and bad syntax still block).
- Organize runs are safer next to LumenBackpacks 0.13: a mismatching backpack (LinkageError) now stops the run cleanly instead of escaping
  into the server tick, a failing final report cannot leave a run half closed, and a run that has not ended after 10 minutes is stopped.
- Empty shulker boxes inside a backpack no longer make runs slow: the backpack size cap is measured once per tick instead of once per box
  and per try, and after a backpack refuses a stack for one empty box the other (identical) empty boxes are not asked again (a near-cap
  backpack with 40 empty boxes: 28 ms -> 5 ms per run in the test).
- Tests: runs with stacks of 16/64 empty boxes in the backpack (closed, open, completely full, inventory full of stacks) prove nothing is
  lost or duplicated; unit tests for the button rules; the test setup now uses LumenBackpacks 0.13.0 and LumenStackableShulkers 0.2.4.

## 0.3.3
- New client option: **hide the panel button** (next to quick stack and restock). Visible by default.
- Quick stack can **ignore the backpack**: the choice is per player and kept on the server (options screen, or `/quickstack backpack false`).
  New server option `ignoreBackpackByDefault` (default false = same behaviour as before) sets it for players who never chose.
  A client only sends its choice once its options were saved or differ from the stock values; the server `stackBackpack` switch still vetoes.

## 0.3.2
- The organize, unload and assign buttons join LumenUI 0.4.0's button column, so they no longer sit on top of other buttons.
- The icon and name of an assigned chest are at the top left (they covered the "Find" button) and long names are cut.
- Container buttons are grouped: to the inventory, to the container, then "to shulkers" further apart. New option to hide the settings button.
- Stonecutter: after cutting, the input is refilled with a full stack of the same item and the recipe selected again.
- Chest search: the outline blinks slowly and lasts 15 s by default (a saved 120 is changed once).
- AutoRestock never restocks totems.
- Command replies are translated (English and Spanish), also for players without the mod.

## 0.3.1
- Fixed **item loss** in Organize (chest to shulker): moving one of your shulker boxes while a run was going, and a box from a stack
  of empty ones landing in that slot, could erase what had just been stored in it.
- Fixed a server error (and a lost recipe click) when shift-clicking a recipe whose ingredients were in the grid and, handed back,
  landed in a locked slot.
- Unload, sort and organize leave alone boxes that cannot be rewritten safely (more than 27 slots, or unopened loot).

## 0.3.0
- New: **chest assignments** ("this item goes in this chest"), global or personal, with icon and name. Assigned items go only to
  their chests, otherwise they stay with you with a message. Editor button on chest windows, `/stashrange assign|unassign|icon|
  name|list|remove` for players without the mod, and a public API (`docs/API.md`). `/stashrange` is now open to every player for
  these subcommands; reload, show, get and set stay for operators.
- Quick stack also takes the loose items of your **backpack** and what the shulker boxes inside it hold (on by default; per player
  in the options or `/quickstack backpack false`, server switch `stackBackpack`). The shulker boxes in your inventory are still
  left alone unless you turn it on (`/quickstack shulkers true`).
- Quick stack keeps things **in shulker boxes**: it completes the boxes in the container, then fills the empty boxes already there
  (also one taken off a stack, with a free slot), and only then uses loose slots. A box of yours holding a single item tops up the
  matching box and goes in whole; if it ends up empty you keep it. A mixed box is shared out and keeps what has no home.
- Changed: quick stack no longer moves your own empty shulker boxes, nor (with the option off) your filled ones because a
  container holds a box of the same colour. Backpacks, mirrors and power items are never moved, nor anything holding one.

## 0.2.0
- New: **crafting from shulkers**. A recipe book click also takes ingredients from the shulker boxes in your inventory, your backpack
  and its shulkers, and at a crafting table, if you turn it on, from containers within quick stack range. Locked slots, backpacks,
  mirrors, power items and anything with data of its own are never used. With the mod on the client those recipes light up; without
  it use `/lumencraft`. Server settings in `config/lumeninventory/craft-server.json`.
- New: **AutoRestock** replaces the backpack hotbar refill. It also takes from the inventory and the shulker boxes in it, can watch
  the off hand, refill at a threshold, handles empty bottles and bowls, and has per player options, `/autorestock` and
  `config/lumeninventory/restock-server.json`. Taking out of shulker boxes is the one exception to "shulkers are never emptied".
  It works without LumenBackpacks too.
- New: **chest search**, ported from LumenChestTracker 0.1.1. Remove that jar. Its settings and the remembered chests of every world
  and server are copied to `config/lumeninventory/`. The optional panel source is now called the LumenMC panel.
- New: **one click crafting** (recipe book and stonecutter), ported from Lumen One Click Crafting 2.5.1. Remove that jar. Its settings
  are copied to `config/lumeninventory/oneclick.json`; keys keep their bindings.
- Fix: on the stonecutter, clicking or Shift-clicking the recipe that was already selected did nothing; an update that never came
  could leave the stonecutter ignoring clicks; a plain click with a full inventory cuts nothing instead of risking the whole stack.
  Ingredients are never taken from locked slots.

## 0.1.0
First release. Merges LumenTidyUp 0.5.4, LumenStashRange 0.7.4, LumenAutoShulker 0.4.4 and LumenChestToShulker 0.7.5.

- Configs under `config/lumeninventory/`, copied once from both generations of the old names; one slot lock store for everything.
- New network channels `lumeninventory:*_v1`.
- Auto shulker also uses a carried backpack, and takes a box off a stack of empty shulkers when a slot is free for it (`peelStacks`).
- The unload button only works on placed chests, barrels and shulker boxes (now including shulker boxes, no longer ender chests,
  backpacks or minecarts).
- Needs LumenBackpacks 0.6.0+ when that mod is installed: AutoSwitch loans are returned before items move, and a second backpack is
  never put into your inventory.
- Fixed: sorting with two equal empty shulkers failed when empty shulkers stack (LumenStackableShulkers).
- Fixed: "restock" by type no longer treats a mirror or a backpack as the vanilla item it is made of.
