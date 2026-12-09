package dev.lumenmc.inventory.chest;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;

/**
 * One place that boots Minecraft's registries for unit tests. Synchronized and idempotent, and a failed boot is
 * remembered and rethrown with the original cause, so a flaky start never turns into confusing NoClassDefFoundErrors
 * in the other test classes.
 */
final class McBoot {
    private static boolean done;
    private static Throwable failure;

    private McBoot() {
    }

    static synchronized void boot() {
        if (failure != null) throw new IllegalStateException("Minecraft bootstrap failed earlier in this JVM", failure);
        if (done) return;
        try {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
            // Item components are normally bound at datapack load; give every item a plain stack size for unit tests.
            DataComponentMap plain = DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build();
            BuiltInRegistries.ITEM.listElements().forEach(h -> {
                if (!h.areComponentsBound()) h.bindComponents(plain);
            });
            done = true;
        } catch (Throwable t) {
            failure = t;
            throw t;
        }
    }
}
