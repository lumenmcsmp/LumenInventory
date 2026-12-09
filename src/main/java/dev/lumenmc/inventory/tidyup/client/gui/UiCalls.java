package dev.lumenmc.inventory.tidyup.client.gui;

import dev.lumenmc.inventory.tidyup.logic.Op;
import dev.lumenmc.ui.feedback.Toasts;
import dev.lumenmc.ui.feedback.Tooltips;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** Direct LumenUI calls. Only reached through {@link UiBridge} after checking the mod is loaded. */
final class UiCalls {
    private UiCalls() {}

    static Tooltip tooltip(String key, Op op) {
        Tooltips.Builder b = Tooltips.builder().title(Component.translatable(key + ".title").getString())
                .line(Component.translatable(key + ".line").getString());
        if (op == Op.SORT) b.hint(Component.translatable("lumentidyup.tip.sort_modifiers").getString());
        return b.build();
    }

    static void toast(Component message, boolean bad) {
        Component title = Component.literal("LumenInventory");
        if (bad) Toasts.warn(title, message); else Toasts.info(title, message);
    }
}
