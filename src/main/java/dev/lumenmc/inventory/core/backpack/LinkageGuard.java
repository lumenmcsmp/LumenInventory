package dev.lumenmc.inventory.core.backpack;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Calls into an optional mod: a LinkageError (missing class or method, i.e. a different version) becomes a fallback value instead of escaping. */
final class LinkageGuard {
    private LinkageGuard() {}

    static <T> T call(Supplier<T> call, T fallback, Consumer<LinkageError> onFail) {
        try {
            return call.get();
        } catch (LinkageError e) {
            onFail.accept(e);
            return fallback;
        }
    }
}
