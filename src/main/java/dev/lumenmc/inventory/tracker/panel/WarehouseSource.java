package dev.lumenmc.inventory.tracker.panel;

import dev.lumenmc.inventory.tracker.logic.ContainerRecord;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Optional second source of containers: the shared warehouse of a LumenMC panel. Off by default.
 * Implementations return records with {@code panel = true}; they must never throw, a failure completes the future exceptionally.
 */
public interface WarehouseSource {
    CompletableFuture<List<ContainerRecord>> fetch();

    /** The source used while the panel is off: nothing. */
    WarehouseSource NONE = () -> CompletableFuture.completedFuture(List.of());
}
