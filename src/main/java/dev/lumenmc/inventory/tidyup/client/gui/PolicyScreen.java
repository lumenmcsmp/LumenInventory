package dev.lumenmc.inventory.tidyup.client.gui;

import net.minecraft.client.resources.language.I18n;
import dev.lumenmc.inventory.tidyup.client.ClientConfig;
import dev.lumenmc.inventory.tidyup.logic.MenuPolicy;
import dev.lumenmc.inventory.tidyup.logic.Op;
import dev.lumenmc.ui.config.ConfigBuilder;
import java.util.List;
import java.util.TreeSet;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Editor for one menu class: which operations show a button or work at all, ignored slots, auto-sort. */
final class PolicyScreen {
    private PolicyScreen() {}

    static Screen create(Screen parent, String menuClass, Component title) {
        MenuPolicy p = ClientConfig.get().policies.computeIfAbsent(menuClass, k -> new MenuPolicy());
        List<MenuPolicy.Mode> modes = List.of(MenuPolicy.Mode.values());
        ConfigBuilder b = ConfigBuilder.create(Component.translatable("lumentidyup.policy.title", title)).onSave(ClientConfig::save)
                .section(I18n.get("lumentidyup.ui.operations"));
        for (Op op : Op.values()) {
            b.choice(Component.translatable("lumentidyup.op." + op.name().toLowerCase()), modes, () -> p.of(op), m -> p.set(op, m),
                    MenuPolicy.Mode.KEYBIND_BUTTON, m -> Component.translatable("lumentidyup.mode." + m.name().toLowerCase()));
        }
        b.section(I18n.get("lumentidyup.ui.behavior"))
                .toggle(I18n.get("lumentidyup.ui.sort_when_opened"), () -> p.autoSort, v -> p.autoSort = v, false)
                .tooltip(I18n.get("lumentidyup.ui.sorts_the_container_side_right_after_the"))
                .text(I18n.get("lumentidyup.ui.ignored_slots"), () -> join(p.ignoredSlots), v -> p.ignoredSlots = parse(v), "", 200)
                .tooltip(I18n.get("lumentidyup.ui.menu_slot_numbers_comma_separated_or_hol"))
                .section(I18n.get("lumentidyup.ui.menu"))
                .text(I18n.get("lumentidyup.ui.menu_class"), () -> menuClass, v -> {}, menuClass, 300)
                .action(I18n.get("lumentidyup.ui.forget_this_menu_use_defaults"), () -> {
                    ClientConfig.get().policies.remove(menuClass);
                    ClientConfig.save();
                });
        return b.build(parent);
    }

    private static String join(TreeSet<Integer> set) {
        StringBuilder sb = new StringBuilder();
        for (int i : set) sb.append(sb.isEmpty() ? "" : ",").append(i);
        return sb.toString();
    }

    private static TreeSet<Integer> parse(String text) {
        TreeSet<Integer> out = new TreeSet<>();
        for (String part : text.split("[,\\s]+")) {
            try {
                int v = Integer.parseInt(part.trim());
                if (v >= 0 && v < 1000) out.add(v);
            } catch (NumberFormatException ignored) {
                // skip junk
            }
        }
        return out;
    }
}
