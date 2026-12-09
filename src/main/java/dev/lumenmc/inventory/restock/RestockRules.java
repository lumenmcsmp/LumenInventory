package dev.lumenmc.inventory.restock;

/** The decision of whether a watched slot needs restocking, without Minecraft types (unit tested). */
public final class RestockRules {
    private RestockRules() {}

    public enum Event {
        NONE,
        /** The last item is gone. */
        USED_UP,
        /** The last item turned into its empty container (bottle, bowl, bucket). */
        REMAINDER,
        /** One was used and the stack is at or under the threshold. */
        LOW
    }

    /**
     * @param before      count in the slot last tick
     * @param now         count now (0 = empty)
     * @param sameStack   the slot holds the same item with the same components as last tick
     * @param remainder   the slot holds what the old item leaves behind when used
     * @param totalBefore how many of the old item the player had in the whole inventory window last tick
     * @param totalNow    ... and has now: unless it went down nothing was used, only moved
     */
    public static Event event(int before, int now, boolean sameStack, boolean remainder, int totalBefore, int totalNow, int threshold) {
        if (before <= 0 || totalNow >= totalBefore) return Event.NONE;
        // only one at a time disappears by being used; bigger jumps are drags, drops and quick moves
        if (now == 0) return before == 1 ? Event.USED_UP : Event.NONE;
        if (remainder) return before == 1 ? Event.REMAINDER : Event.NONE;
        return sameStack && before - now == 1 && now <= threshold ? Event.LOW : Event.NONE;
    }
}
