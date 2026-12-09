package dev.lumenmc.inventory.tidyup.client.gui;

import net.minecraft.client.resources.language.I18n;
import dev.lumenmc.inventory.tidyup.client.ClientConfig;
import dev.lumenmc.inventory.tidyup.logic.MenuPolicy;
import dev.lumenmc.ui.dialog.TextPrompt;
import dev.lumenmc.ui.screen.ListScreen;
import dev.lumenmc.ui.widget.ListView;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** All menu classes with a stored policy. Menus are added from the gear button in-game, or by class name here. */
final class PoliciesScreen {
    private PoliciesScreen() {}

    static Screen create(Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        Runnable reopen = () -> mc.execute(() -> mc.setScreenAndShow(create(parent)));
        Screen[] self = new Screen[1];
        self[0] = ListScreen.<String>builder(Component.translatable("lumentidyup.policies.title"),
                        () -> new ArrayList<>(ClientConfig.get().policies.keySet()), s -> s, s -> s)
                .title(s -> Component.literal(s.substring(s.lastIndexOf('.') + 1)))
                .subtitle(s -> Component.literal(summary(ClientConfig.get().policies.get(s)) + "  " + s))
                .emptyText(Component.translatable("lumentidyup.policies.empty"))
                .action(ListView.RowAction.<String>of(I18n.get("lumentidyup.ui.edit"), 34, s ->
                        mc.setScreenAndShow(PolicyScreen.create(self[0], s, Component.literal(s)))))
                .action(ListView.RowAction.<String>of("✕", 22, s -> {
                    ClientConfig.get().policies.remove(s);
                    ClientConfig.save();
                    reopen.run();
                }))
                .extra(Component.translatable("lumentidyup.policies.add"), () -> TextPrompt.open(self[0], I18n.get("lumentidyup.ui.menu_class_name"), "", v -> {
                    if (!v.isBlank()) {
                        ClientConfig.get().policies.computeIfAbsent(v.trim(), k -> new MenuPolicy());
                        ClientConfig.save();
                        reopen.run();
                    }
                }))
                .build(parent);
        return self[0];
    }

    private static String summary(MenuPolicy p) {
        if (p == null) return "";
        if (p.isBlocked()) return I18n.get("lumentidyup.ui.blocked");
        return "[" + (p.autoSort ? I18n.get("lumentidyup.ui.summary_auto") : "") + p.ignoredSlots.size() + I18n.get("lumentidyup.ui.summary_ignored");
    }
}
