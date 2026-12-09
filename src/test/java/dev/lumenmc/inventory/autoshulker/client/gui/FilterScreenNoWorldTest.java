package dev.lumenmc.inventory.autoshulker.client.gui;

import java.lang.reflect.Method;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The filter list opened from Mod Menu on the title screen: no world, so item components are not bound yet.
 * Needs its own JVM (forkEvery = 1), other test classes bind the components.
 */
class FilterScreenNoWorldTest {
    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Object call(String name, String arg) throws Exception {
        Method m = FilterScreen.class.getDeclaredMethod(name, String.class);
        m.setAccessible(true);
        return m.invoke(null, arg);
    }

    @Test
    void rowsAreTextOnlyWithoutAWorld() throws Exception {
        assertFalse(Items.STONE.builtInRegistryHolder().areComponentsBound(), "test needs unbound components");
        assertTrue(((ItemStack) call("stackOf", "minecraft:stone")).isEmpty());
        assertTrue(((Component) call("label", "minecraft:stone")).getString().toLowerCase(java.util.Locale.ROOT).endsWith("stone"));
        assertEquals("not:an_item", ((Component) call("label", "not:an_item")).getString());
    }
}
