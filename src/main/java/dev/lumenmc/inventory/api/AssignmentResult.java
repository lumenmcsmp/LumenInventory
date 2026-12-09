package dev.lumenmc.inventory.api;

/**
 * Outcome of a change.
 *
 * @param status     what happened
 * @param assignment the rule as stored now; null when it was removed or nothing was stored
 */
public record AssignmentResult(Status status, ChestAssignment assignment) {
    public enum Status {
        OK,
        /** Assignments are switched off in the server config. */
        DISABLED,
        /** assignments.json cannot be read; it is not written until it is fixed. */
        BROKEN,
        /** The position is loaded and holds no storage container. */
        NOT_A_CONTAINER,
        /** The chunk is not loaded and there is no stored entry there to edit. */
        NOT_LOADED,
        /** Unknown dimension. */
        UNKNOWN_DIMENSION,
        /** An item or icon id that does not exist. */
        BAD_ITEM,
        /** Over the limit of items per rule or of rules. */
        TOO_MANY,
        /** There was nothing to remove or change. */
        NOTHING,
        /** Changed in memory but the file could not be written. */
        SAVE_FAILED
    }

    public boolean ok() {
        return status == Status.OK;
    }
}
