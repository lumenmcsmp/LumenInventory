package dev.lumenmc.inventory.oneclick.operation;

@FunctionalInterface
public interface DeferredOperation {
   DeferredOperation onNextUpdate();
}
