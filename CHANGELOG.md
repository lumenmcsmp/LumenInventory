# Changelog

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
