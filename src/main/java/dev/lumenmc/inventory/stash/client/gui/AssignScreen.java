package dev.lumenmc.inventory.stash.client.gui;

import dev.lumenmc.inventory.stash.assign.Assignments.Op;
import dev.lumenmc.inventory.stash.client.AssignClient;
import dev.lumenmc.inventory.stash.net.AssignState;
import dev.lumenmc.inventory.stash.net.RuleData;
import dev.lumenmc.ui.dialog.ItemPicker;
import dev.lumenmc.ui.dialog.TextPrompt;
import dev.lumenmc.ui.screen.ListScreen;
import dev.lumenmc.ui.widget.ListView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Edits the rules of one chest: scope, items, icon and name. The server decides; every answer rebuilds the screen. */
public final class AssignScreen {
    private static boolean global;
    private static Screen current;
    private static AssignState shown;

    private AssignScreen() {}

    private static Component t(String key, Object... args) {
        return Component.translatable("lumenstashrange.assign_screen." + key, args);
    }

    /** The server answered an edit: refresh the editor if it is the one on screen. */
    public static void update(Minecraft mc, AssignState state) {
        if (shown != null && shown.pos().equals(state.pos()) && current != null && mc.gui.screen() == current) {
            mc.setScreenAndShow(create(state));
        }
    }

    public static Screen create(AssignState state) {
        Minecraft mc = Minecraft.getInstance();
        shown = state;
        RuleData rule = global ? state.global() : state.personal();
        Screen[] self = new Screen[1];
        Component title = t(global ? "title_global" : "title_personal", rule.name().isEmpty()
                ? state.pos().getX() + " " + state.pos().getY() + " " + state.pos().getZ() : rule.name());
        ListScreen.Builder<String> b = ListScreen.<String>builder(title, rule::items, s -> s,
                        s -> AssignClient.stack(s).getHoverName().getString() + " " + s)
                .title(s -> AssignClient.stack(s).getHoverName())
                .subtitle(Component::literal)
                .icon(AssignClient::stack)
                .emptyText(t("empty"))
                .action(ListView.RowAction.<String>of("✕", 22, s -> AssignClient.edit(state.pos(), global, Op.REMOVE, s)));
        b.extra(t(global ? "scope_global" : "scope_personal"), () -> {
            global = !global;
            mc.setScreenAndShow(create(state));
        });
        b.extra(t("add_item"), () -> mc.setScreenAndShow(new ItemPicker(self[0], item -> true,
                id -> AssignClient.edit(state.pos(), global, Op.ADD, id))));
        b.extra(t("add_contents"), () -> AssignClient.edit(state.pos(), global, Op.CONTENTS, ""));
        ItemStack icon = AssignClient.stack(rule.icon());
        b.extra(icon.isEmpty() ? t("icon") : t("icon_clear", icon.getHoverName()), () -> {
            if (!icon.isEmpty()) {
                AssignClient.edit(state.pos(), global, Op.ICON, "");
                return;
            }
            mc.setScreenAndShow(new ItemPicker(self[0], item -> true, id -> AssignClient.edit(state.pos(), global, Op.ICON, id)));
        });
        b.extra(t("name"), () -> TextPrompt.open(self[0], t("name_prompt").getString(), rule.name(),
                v -> AssignClient.edit(state.pos(), global, Op.NAME, v)));
        b.extra(t("mailbox"), () -> {
            // LumenMC server mod: this chest becomes the warehouse mailbox (the server checks it is a chest or barrel in reach)
            var pos = state.pos();
            if (mc.player != null) mc.player.connection.sendCommand("lumen mailbox set " + pos.getX() + " " + pos.getY() + " " + pos.getZ());
        });
        b.extra(t("clear"), () -> AssignClient.edit(state.pos(), global, Op.CLEAR, ""));
        b.extrasPerRow(3);
        self[0] = b.build((Screen) null);
        current = self[0];
        return self[0];
    }
}
