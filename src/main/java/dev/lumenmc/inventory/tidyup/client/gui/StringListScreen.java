package dev.lumenmc.inventory.tidyup.client.gui;

import net.minecraft.client.resources.language.I18n;
import dev.lumenmc.inventory.tidyup.logic.Rule;
import dev.lumenmc.ui.dialog.ItemPicker;
import dev.lumenmc.ui.dialog.TextPrompt;
import dev.lumenmc.ui.screen.ListScreen;
import dev.lumenmc.ui.widget.ListView;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Ordered list of strings with up/down/remove: used for start/end item overrides and custom sort rules. */
final class StringListScreen {
    private StringListScreen() {}

    /** @param rules true = "item:/tag:/mod:" rules, false = plain item ids */
    static Screen create(Screen parent, Component title, List<String> data, Runnable save, boolean rules) {
        Minecraft mc = Minecraft.getInstance();
        Runnable reopen = () -> mc.execute(() -> mc.setScreenAndShow(create(parent, title, data, save, rules)));
        Screen[] self = new Screen[1];
        ListScreen.Builder<String> b = ListScreen.<String>builder(title, () -> List.copyOf(data), s -> s, s -> s)
                .title(s -> Component.literal(label(s, data, rules)))
                .emptyText(Component.translatable(rules ? "lumentidyup.rules.empty" : "lumentidyup.items.empty"))
                .action(ListView.RowAction.<String>of("▲", 22, s -> move(data, s, -1, save, reopen)))
                .action(ListView.RowAction.<String>of("▼", 22, s -> move(data, s, 1, save, reopen)))
                .action(ListView.RowAction.<String>of("✕", 22, s -> {
                    data.remove(s);
                    save.run();
                    reopen.run();
                }));
        Runnable addItem = () -> mc.setScreenAndShow(new ItemPicker(self[0], id -> add(data, rules ? "item:" + id : id, save, reopen)));
        b.extra(Component.translatable("lumentidyup.add_item"), addItem);
        if (rules) {
            b.extra(Component.translatable("lumentidyup.add_tag"), () -> TextPrompt.open(self[0], I18n.get("lumentidyup.ui.tag_e_g_minecraft_logs"), "",
                    v -> add(data, "tag:" + v, save, reopen)));
            b.extra(Component.translatable("lumentidyup.add_mod"), () -> TextPrompt.open(self[0], I18n.get("lumentidyup.ui.mod_id_e_g_create"), "",
                    v -> add(data, "mod:" + v, save, reopen)));
        }
        self[0] = b.build(parent);
        return self[0];
    }

    private static String label(String s, List<String> data, boolean rules) {
        return (data.indexOf(s) + 1) + ". " + s;
    }

    private static void add(List<String> data, String value, Runnable save, Runnable reopen) {
        boolean prefixed = value.startsWith("item:") || value.startsWith("tag:") || value.startsWith("mod:");
        boolean valid = prefixed ? Rule.parse(value) != null : value.indexOf(':') > 0;
        if (!valid || data.contains(value)) return;
        data.add(value);
        save.run();
        reopen.run();
    }

    private static void move(List<String> data, String s, int dir, Runnable save, Runnable reopen) {
        int i = data.indexOf(s), j = i + dir;
        if (i < 0 || j < 0 || j >= data.size()) return;
        data.set(i, data.get(j));
        data.set(j, s);
        save.run();
        reopen.run();
    }
}
