package dev.lumenmc.inventory.tidyup.logic;

import java.util.ArrayList;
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

    /**
     * Hotbar slots whose last item was just used up: they held exactly one item last tick and are empty now.
     * (Bigger stacks vanishing in one tick are moves, drags or drops, not use, so they do not count.)
     */
    public static List<Integer> usedUp(int[] before, int[] now) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < Math.min(before.length, now.length); i++) if (before[i] == 1 && now[i] == 0) out.add(i);
        return out;
    }
}
