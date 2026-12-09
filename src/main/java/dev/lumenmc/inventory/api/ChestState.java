package dev.lumenmc.inventory.api;

/** What is known about an assigned container right now. */
public enum ChestState {
    /** Loaded and there. */
    PRESENT,
    /** It was seen to be gone; its rules are kept until removed. */
    MISSING,
    /** Its chunk is not loaded: nothing new is known, the rules are kept. */
    UNLOADED
}
