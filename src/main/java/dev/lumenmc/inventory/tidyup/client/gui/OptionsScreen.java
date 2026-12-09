package dev.lumenmc.inventory.tidyup.client.gui;

import net.minecraft.client.resources.language.I18n;
import dev.lumenmc.inventory.tidyup.client.ClientConfig;
import dev.lumenmc.inventory.tidyup.client.LockMark;
import dev.lumenmc.inventory.tidyup.client.LockStore;
import dev.lumenmc.inventory.tidyup.logic.SortOrder;
import dev.lumenmc.ui.config.ConfigBuilder;
import dev.lumenmc.ui.dialog.ConfirmDialog;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Main options screen (also the Mod Menu config screen). */
public final class OptionsScreen {
    private OptionsScreen() {}

    public static Screen create(Screen parent) {
        ClientConfig c = ClientConfig.get();
        Minecraft mc = Minecraft.getInstance();
        Screen[] self = new Screen[1];
        List<SortOrder> orders = List.of(SortOrder.values());
        ConfigBuilder b = ConfigBuilder.create("LumenInventory").onSave(ClientConfig::save)
                .section(I18n.get("lumentidyup.ui.sorting"))
                .choice(I18n.get("lumentidyup.ui.sort_order"), orders, () -> c.sortOrder, v -> c.sortOrder = v, SortOrder.CREATIVE, OptionsScreen::name)
                .choice(I18n.get("lumentidyup.ui.shift_sort_order"), orders, () -> c.shiftSortOrder, v -> c.shiftSortOrder = v, SortOrder.QUANTITY, OptionsScreen::name)
                .choice(I18n.get("lumentidyup.ui.ctrl_sort_order"), orders, () -> c.ctrlSortOrder, v -> c.ctrlSortOrder = v, SortOrder.ALPHABET, OptionsScreen::name)
                .choice(I18n.get("lumentidyup.ui.alt_sort_order"), orders, () -> c.altSortOrder, v -> c.altSortOrder = v, SortOrder.RAW_ID, OptionsScreen::name)
                .toggle(I18n.get("lumentidyup.ui.include_hotbar"), () -> c.includeHotbar, v -> c.includeHotbar = v, false)
                .tooltip(I18n.get("lumentidyup.ui.off_default_the_hotbar_is_never_sorted_f"))
                .toggle(I18n.get("lumentidyup.ui.shulker_extract"), () -> c.useShulkers, v -> c.useShulkers = v, true)
                .toggle(I18n.get("lumentidyup.ui.shulker_sort_inside"), () -> c.sortInsideShulkers, v -> c.sortInsideShulkers = v, true)
                .tooltip(I18n.get("lumentidyup.ui.shulker_extract_tip"))
                .toggle(I18n.get("lumentidyup.ui.shulker_exclude_uniform"), () -> c.shulkerExcludeUniform, v -> c.shulkerExcludeUniform = v, true)
                .tooltip(I18n.get("lumentidyup.ui.shulker_exclude_uniform_tip"))
                .toggle(I18n.get("lumentidyup.ui.shulker_unload"), () -> c.unloadShulkers, v -> c.unloadShulkers = v, false)
                .tooltip(I18n.get("lumentidyup.ui.shulker_unload_tip"))
                .toggle(I18n.get("lumentidyup.ui.middle_click_sorts"), () -> c.middleClickSort, v -> c.middleClickSort = v, true)
                .action(I18n.get("lumentidyup.ui.edit_custom_sort_rules"), () -> mc.setScreenAndShow(
                        StringListScreen.create(self[0], Component.translatable("lumentidyup.rules.title"), c.customRules, ClientConfig::save, true)))
                .action(I18n.get("lumentidyup.ui.items_always_first"), () -> mc.setScreenAndShow(
                        StringListScreen.create(self[0], Component.translatable("lumentidyup.start.title"), c.startOverrideItems, ClientConfig::save, false)))
                .action(I18n.get("lumentidyup.ui.items_always_last"), () -> mc.setScreenAndShow(
                        StringListScreen.create(self[0], Component.translatable("lumentidyup.end.title"), c.endOverrideItems, ClientConfig::save, false)))
                .section(I18n.get("lumentidyup.ui.buttons"))
                .toggle(I18n.get("lumentidyup.ui.show_buttons"), () -> c.showButtons, v -> c.showButtons = v, true)
                .toggle(I18n.get("lumentidyup.ui.show_settings_button"), () -> c.showSettingsButton, v -> c.showSettingsButton = v, true)
                .toggle(I18n.get("lumentidyup.ui.horizontal_buttons"), () -> c.buttonsHorizontal, v -> c.buttonsHorizontal = v, false)
                .choice(I18n.get("lumentidyup.ui.button_corner"), java.util.List.of(ClientConfig.ButtonCorner.values()), () -> c.buttonCorner,
                        v -> c.buttonCorner = v, ClientConfig.ButtonCorner.GRID,
                        v -> Component.translatable("lumentidyup.corner." + v.name().toLowerCase()))
                .integer(I18n.get("lumentidyup.ui.button_offset_x"), () -> c.buttonOffsetX, v -> c.buttonOffsetX = v, 0, -200, 200)
                .integer(I18n.get("lumentidyup.ui.button_offset_y"), () -> c.buttonOffsetY, v -> c.buttonOffsetY = v, 0, -200, 200)
                .integer(I18n.get("lumentidyup.ui.backpack_offset_x"), () -> c.backpackButtonOffsetX, v -> c.backpackButtonOffsetX = v, 0, -400, 400)
                .tooltip(I18n.get("lumentidyup.ui.backpack_offset_tip"))
                .integer(I18n.get("lumentidyup.ui.backpack_offset_y"), () -> c.backpackButtonOffsetY, v -> c.backpackButtonOffsetY = v, 0, -400, 400)
                .toggle(I18n.get("lumentidyup.ui.replace_traveler_s_backpack_sorting"), () -> c.replaceBackpackSort, v -> c.replaceBackpackSort = v, true)
                .tooltip(I18n.get("lumentidyup.ui.hides_the_backpack_s_own_sort_buttons_ti"))
                .action(I18n.get("lumentidyup.ui.menu_policies"), () -> mc.setScreenAndShow(PoliciesScreen.create(self[0])))
                .section(I18n.get("lumentidyup.ui.speed"))
                .toggle(I18n.get("lumentidyup.ui.click_fallback"), () -> c.useClientFallback, v -> c.useClientFallback = v, true)
                .tooltip(I18n.get("lumentidyup.ui.without_lumentidyup_on_the_server_do_the_work"))
                .integer(I18n.get("lumentidyup.ui.packets_per_tick"), () -> c.packetsPerTick, v -> c.packetsPerTick = v, 6, 1, 200)
                .integer(I18n.get("lumentidyup.ui.auto_sort_delay_ticks"), () -> c.autoOpDelay, v -> c.autoOpDelay = v, 2, 1, 20)
                .section(I18n.get("lumentidyup.ui.locks"))
                .text(I18n.get("lumentidyup.ui.lock_mark_color"), () -> c.lockMarkColor,
                        v -> c.lockMarkColor = LockMark.parseColor(v) == null ? c.lockMarkColor : (v.trim().startsWith("#") ? v.trim() : "#" + v.trim()), "#D03030", 9)
                .integer(I18n.get("lumentidyup.ui.lock_mark_opacity"), () -> c.lockMarkOpacity, v -> c.lockMarkOpacity = v, 100, 0, 100)
                .integer(I18n.get("lumentidyup.ui.lock_mark_size"), () -> c.lockMarkRadius, v -> c.lockMarkRadius = LockMark.clampRadius(v), LockMark.DEFAULT_RADIUS, 1, LockMark.MAX_RADIUS)
                .action(I18n.get("lumentidyup.ui.clear_all_locks_in_this_world"), () -> ConfirmDialog.open(self[0], I18n.get("lumentidyup.ui.clear_locks"),
                        I18n.get("lumentidyup.ui.unlock_every_slot_in_this_world_server"), I18n.get("lumentidyup.ui.clear"), true, LockStore::clear));
        self[0] = b.build(parent);
        return self[0];
    }

    private static Component name(SortOrder o) {
        return Component.translatable("lumentidyup.order." + o.name().toLowerCase());
    }
}
