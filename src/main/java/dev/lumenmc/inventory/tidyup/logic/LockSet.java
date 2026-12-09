package dev.lumenmc.inventory.tidyup.logic;

/** Set of locked slot indexes within one inventory section; pure logic. Supports up to 64 slots per mask. */
public final class LockSet {
    private final long mask;

    public LockSet(long mask) { this.mask = mask; }

    public static LockSet none() { return new LockSet(0L); }

    public boolean isLocked(int index) {
        return index >= 0 && index < 64 && (mask & (1L << index)) != 0;
    }

    public LockSet with(int index, boolean locked) {
        if (index < 0 || index >= 64) return this;
        return new LockSet(locked ? mask | (1L << index) : mask & ~(1L << index));
    }

    public long mask() { return mask; }
}
