package dev.lumenmc.inventory.tidyup.logic;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/**
 * Refill decisions without Minecraft types, so they are unit tested with fakes. Real sources (the equipped backpack,
 * the shulkers inside it) are adapted to {@link Stash} by the LumenBackpacks compat.
 */
public final class Refill {
    private Refill() {}

    /** Something items can be taken from. {@code take} returns pieces that add up to at most {@code max}. */
    public interface Stash<T> {
        List<T> take(int max);
    }

    /**
     * Tops a stack of {@code have} items up to {@code cap} from the stashes in order (first stash first). Every piece
     * taken is handed to {@code sink}. Never takes more than the room left. Returns how many were taken.
     */
    public static <T> int topUp(int have, int cap, ToIntFunction<T> count, List<? extends Stash<T>> stashes, Consumer<T> sink) {
        int need = cap - have;
        int taken = 0;
        for (Stash<T> st : stashes) {
            if (need <= 0) break;
            for (T piece : st.take(need)) {
                int n = count.applyAsInt(piece);
                if (n <= 0) continue;
                sink.accept(piece);
                taken += n;
                need -= n;
            }
        }
        return taken;
    }
}
