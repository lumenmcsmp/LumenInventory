# Changelog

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
