package dev.lumenmc.inventory.oneclick.config;

import dev.lumenmc.ui.config.ConfigBuilder;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Settings screen built on LumenUI (26.3). Same options as the YACL screen, plus layout freeze and hold-to-repeat. */
@Environment(EnvType.CLIENT)
public final class OneClickCraftingLumenScreen {
   private static final String K = "config.lumenoneclickcrafting.";

   private OneClickCraftingLumenScreen() {
   }

   private static Component t(String key) {
      return Component.translatable(K + key);
   }

   public static Screen create(Screen parent) {
      OneClickCraftingConfig c = OneClickCraftingConfig.getInstance();
      return ConfigBuilder.create(t("title"))
         .onSave(OneClickCraftingConfig::saveModConfig)
         .toggle(t("enabled"), c::isEnabled, c::setEnabled, true)
         .tooltip(t("enabled.tooltip"))
         .section(t("section.stable").getString())
         .toggle(t("freeze_layout"), c::isFreezeLayout, c::setFreezeLayout, OneClickCraftingConfig.DEFAULT_FREEZE_LAYOUT)
         .tooltip(t("freeze_layout.tooltip"))
         .integer(t("freeze_timeout"), c::getFreezeTimeoutMs, c::setFreezeTimeoutMs,
            OneClickCraftingConfig.DEFAULT_FREEZE_TIMEOUT_MS, 200, 3000)
         .tooltip(t("freeze_timeout.tooltip"))
         .toggle(t("hold_repeat"), c::isHoldRepeat, c::setHoldRepeat, OneClickCraftingConfig.DEFAULT_HOLD_REPEAT)
         .tooltip(t("hold_repeat.tooltip"))
         .section(t("section.input").getString())
         .toggle(t("stonecutter"), c::isEnableStonecutter, c::setEnableStonecutter, OneClickCraftingConfig.DEFAULT_ENABLE_STONECUTTER)
         .tooltip(t("stonecutter.tooltip"))
         .toggle(t("left_click"), c::isEnableLeftClick, c::setEnableLeftClick, OneClickCraftingConfig.DEFAULT_ENABLE_LEFT_CLICK)
         .tooltip(t("left_click.tooltip"))
         .toggle(t("right_click"), c::isEnableRightClick, c::setEnableRightClick, OneClickCraftingConfig.DEFAULT_ENABLE_RIGHT_CLICK)
         .tooltip(t("right_click.tooltip"))
         .toggle(t("always_on"), c::isAlwaysOn, c::setAlwaysOn, OneClickCraftingConfig.DEFAULT_ALWAYS_ON)
         .tooltip(t("always_on.tooltip"))
         .toggle(t("alt_hold"), c::isAltHold, c::setAltHold, OneClickCraftingConfig.DEFAULT_ALT_HOLD)
         .tooltip(t("alt_hold.tooltip"))
         .toggle(t("ctrl_hold"), c::isCtrlHold, c::setCtrlHold, OneClickCraftingConfig.DEFAULT_CTRL_HOLD)
         .tooltip(t("ctrl_hold.tooltip"))
         .toggle(t("drop_enable"), c::isDropEnable, c::setDropEnable, OneClickCraftingConfig.DEFAULT_DROP_ENABLE)
         .tooltip(t("drop_enable.tooltip"))
         .section(t("section.repeat").getString())
         .integer(t("repeat_delay"), c::getRepeatDelay, c::setRepeatDelay, OneClickCraftingConfig.DEFAULT_REPEAT_DELAY, 0, 40)
         .tooltip(t("repeat_delay.tooltip"))
         .integer(t("repeat_interval"), c::getRepeatInterval, c::setRepeatInterval, OneClickCraftingConfig.DEFAULT_REPEAT_INTERVAL, 0, 40)
         .tooltip(t("repeat_interval.tooltip"))
         .section(t("section.debug").getString())
         .toggle(t("debug_logging"), c::isDebugLogging, c::setDebugLogging, OneClickCraftingConfig.DEFAULT_DEBUG_LOGGING)
         .tooltip(t("debug_logging.tooltip"))
         .build(parent);
   }
}
