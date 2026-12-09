package dev.lumenmc.inventory.api;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;

/**
 * One rule of one container. Immutable snapshot.
 *
 * @param dimension dimension id, e.g. {@code minecraft:overworld}
 * @param pos       the container's identity (a double chest: its lower position)
 * @param otherHalf the other half of a double chest, or null
 * @param owner     the player the rule belongs to, or null for a global rule
 * @param items     item ids that go in this container
 * @param icon      item id used as its icon, or ""
 * @param name      its name, or ""
 */
public record ChestAssignment(String dimension, BlockPos pos, BlockPos otherHalf, UUID owner, List<String> items, String icon,
                              String name, ChestState state) {}
