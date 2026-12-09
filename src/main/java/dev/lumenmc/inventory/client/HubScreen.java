package dev.lumenmc.inventory.client;

import dev.lumenmc.ui.config.ConfigBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** One entry per module, each opening that module's own options. Only used with LumenUI. */
public final class HubScreen {
    private HubScreen() {}

    public static Screen create(Screen parent) {
        ConfigBuilder b = ConfigBuilder.create(Component.literal("LumenInventory"));
        add(b, "lumeninventory.hub.tidyup", dev.lumenmc.inventory.tidyup.client.gui.OptionsScreen::create);
        add(b, "lumeninventory.hub.stash", dev.lumenmc.inventory.stash.client.gui.OptionsScreen::create);
        add(b, "lumeninventory.hub.autoshulker", dev.lumenmc.inventory.autoshulker.client.gui.OptionsScreen::create);
        add(b, "lumeninventory.hub.chest", dev.lumenmc.inventory.chest.gui.OptionsScreen::create);
        add(b, "lumeninventory.hub.oneclick", dev.lumenmc.inventory.oneclick.config.OneClickCraftingLumenScreen::create);
        add(b, "lumeninventory.hub.tracker", dev.lumenmc.inventory.tracker.client.gui.OptionsScreen::create);
        add(b, "lumeninventory.hub.restock", dev.lumenmc.inventory.restock.client.OptionsScreen::create);
        add(b, "lumeninventory.hub.craft", dev.lumenmc.inventory.craft.client.OptionsScreen::create);
        return b.build(parent);
    }

    private static void add(ConfigBuilder b, String key, java.util.function.UnaryOperator<Screen> screen) {
        b.action(Component.translatable(key), () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreenAndShow(screen.apply(mc.gui.screen()));
        });
    }
}
