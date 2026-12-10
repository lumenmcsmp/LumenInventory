# Chest assignments API (`dev.lumenmc.inventory.api`)

Server side API for "this item goes in this chest", since 0.3.0. Meant for other server mods (for example one that serves a web
panel). Nothing here is sent to clients by itself.

## Rules
- **Server thread only.** Every method throws `IllegalStateException` on any other thread. From an HTTP handler use
  `server.submit(() -> ...)` and wait for the future.
- **No permission checks.** The API trusts its caller: you decide who may read or change what (a global rule is editable by any
  player in game; a personal one only by its owner). Item moves still check the player's access when the quick stack runs.
- Nothing loads chunks.

## Types
| Type | Contents |
| --- | --- |
| `ChestAssignment` | `dimension` (`minecraft:overworld`), `pos`, `otherHalf` (double chest, else null), `owner` (null = global), `items` (ids), `icon` (id or ""), `name`, `state` |
| `ChestState` | `PRESENT`, `MISSING` (seen to be gone, rules kept), `UNLOADED` (chunk not loaded, nothing new known) |
| `AssignmentResult` | `status` (`OK`, `DISABLED`, `BROKEN`, `NOT_A_CONTAINER`, `NOT_LOADED`, `UNKNOWN_DIMENSION`, `BAD_ITEM`, `TOO_MANY`, `NOTHING`, `SAVE_FAILED`), `assignment` |

A container is identified by dimension and position; for a double chest `pos` is the lower half, and either half may be passed in.

## `ChestAssignments`
```java
boolean available(MinecraftServer server);                       // false: switched off, or the file is broken
List<ChestAssignment> global(MinecraftServer server);
List<ChestAssignment> personal(MinecraftServer server, UUID player);
Set<UUID> owners(MinecraftServer server);                        // players with rules of their own
Optional<ChestAssignment> get(MinecraftServer server, String dimension, BlockPos pos, UUID owner);   // owner null = global
AssignmentResult set(MinecraftServer server, String dimension, BlockPos pos, UUID owner,
                     List<String> items, String icon, String name);   // replaces; all empty = remove
AssignmentResult remove(MinecraftServer server, String dimension, BlockPos pos, UUID owner);
```
`set` validates item ids (`dirt` and `minecraft:dirt` both work), cleans the name (no control or `§` characters, 40 at most) and
enforces the limits: 54 items per rule, 2000 chests with a global rule, 500 per player. A chest that has no rules yet must be
loaded, so that it can be checked.

## Example
```java
// from an HTTP thread
List<ChestAssignment> chests = server.submit(() -> ChestAssignments.global(server)).join();

AssignmentResult result = server.submit(() -> ChestAssignments.set(server, "minecraft:overworld", new BlockPos(10, 64, -20),
        null, List.of("minecraft:iron_ingot", "minecraft:raw_iron"), "minecraft:iron_ingot", "Iron")).join();
if (!result.ok()) respond(400, result.status().name());
```

To keep LumenInventory optional, put these calls in one class that is only loaded when
`FabricLoader.getInstance().isModLoaded("lumeninventory")`.

## Storage
`<world>/lumeninventory/assignments.json`, written atomically. A file that cannot be read is never written over: assignments and
quick stack stop until an operator fixes it and runs `/lumenstashrange reload`.
