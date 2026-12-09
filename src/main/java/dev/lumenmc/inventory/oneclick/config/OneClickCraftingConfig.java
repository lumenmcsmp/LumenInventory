package dev.lumenmc.inventory.oneclick.config;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.lumenmc.inventory.LumenInventory;
import dev.lumenmc.inventory.core.ConfigFiles;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Environment(EnvType.CLIENT)
public class OneClickCraftingConfig {
   private static final OneClickCraftingConfig INSTANCE;
   private static final Gson GSON;
   public static final boolean DEFAULT_ENABLE_STONECUTTER = true;
   public static final boolean DEFAULT_ENABLE_LEFT_CLICK = false;
   public static final boolean DEFAULT_ENABLE_RIGHT_CLICK = true;
   public static final boolean DEFAULT_ALWAYS_ON = true;
   public static final boolean DEFAULT_ALT_HOLD = true;
   public static final boolean DEFAULT_CTRL_HOLD = true;
   public static final boolean DEFAULT_DROP_ENABLE = true;
   public static final int DEFAULT_REPEAT_DELAY = 6;
   public static final int DEFAULT_REPEAT_INTERVAL = 0;
   public static final boolean DEFAULT_DEBUG_LOGGING = false;
   public static final int DEFAULT_TOGGLE_HOLD_KEYCODE = -1;
   public static final int DEFAULT_REPEAT_LAST_KEYCODE = -1;
   public static final boolean DEFAULT_FREEZE_LAYOUT = true;
   public static final int DEFAULT_FREEZE_TIMEOUT_MS = 1000;
   public static final boolean DEFAULT_HOLD_REPEAT = true;
   static {
      INSTANCE = new OneClickCraftingConfig();
      GSON = new GsonBuilder()
              .setPrettyPrinting()
              .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
              .create();
   }

   private static Path path() {
      return ConfigFiles.file("oneclick.json");
   }

   /** The module switch: off means no quick craft, no frozen book and no hold to repeat. */
   private boolean enabled = true;
   private boolean enableStonecutter = DEFAULT_ENABLE_STONECUTTER;
   private boolean enableLeftClick = DEFAULT_ENABLE_LEFT_CLICK;
   private boolean enableRightClick = DEFAULT_ENABLE_RIGHT_CLICK;
   private boolean alwaysOn = DEFAULT_ALWAYS_ON;
   private boolean altHold = DEFAULT_ALT_HOLD;
   private boolean ctrlHold = DEFAULT_CTRL_HOLD;
   private boolean dropEnable = DEFAULT_DROP_ENABLE;
   private int repeatDelay = DEFAULT_REPEAT_DELAY;
   private int repeatInterval = DEFAULT_REPEAT_INTERVAL;
   private boolean debugLogging = DEFAULT_DEBUG_LOGGING;
   private int toggleHoldKeycode = DEFAULT_TOGGLE_HOLD_KEYCODE;
   private int repeatLastKeycode = DEFAULT_REPEAT_LAST_KEYCODE;
   private boolean freezeLayout = DEFAULT_FREEZE_LAYOUT;
   private int freezeTimeoutMs = DEFAULT_FREEZE_TIMEOUT_MS;
   private boolean holdRepeat = DEFAULT_HOLD_REPEAT;

   public static OneClickCraftingConfig getInstance() {
      return INSTANCE;
   }

   public static void loadModConfig() {
      loadFrom(path());
   }

   /** {@link #loadModConfig()} for an explicit file (tests). A file that cannot be read is kept as it is. */
   public static void loadFrom(Path file) {
      if (!Files.exists(file)) {
         saveTo(file);
         return;
      }
      OneClickCraftingConfig config = null;
      try {
         config = GSON.fromJson(Files.readString(file), OneClickCraftingConfig.class);
      } catch (IOException | RuntimeException e) {
         LumenInventory.LOGGER.error("Could not read {}", file, e);
      }
      if (config == null) {
         try {
            ConfigFiles.backupBroken(file); // a later save from the settings screen cannot lose it
         } catch (IOException e) {
            LumenInventory.LOGGER.error("Could not keep a copy of {}", file, e);
         }
         return;
      }
      OneClickCraftingConfig instance = getInstance();
      instance.enabled = config.enabled;
      instance.enableStonecutter = config.enableStonecutter;
      instance.enableLeftClick = config.enableLeftClick;
      instance.enableRightClick = config.enableRightClick;
      instance.alwaysOn = config.alwaysOn;
      instance.altHold = config.altHold;
      instance.ctrlHold = config.ctrlHold;
      instance.dropEnable = config.dropEnable;
      instance.repeatDelay = Math.clamp(config.repeatDelay, 0, 40);
      instance.repeatInterval = Math.clamp(config.repeatInterval, 0, 40);
      instance.debugLogging = config.debugLogging;
      instance.toggleHoldKeycode = config.toggleHoldKeycode;
      instance.repeatLastKeycode = config.repeatLastKeycode;
      instance.freezeLayout = config.freezeLayout;
      instance.freezeTimeoutMs = config.freezeTimeoutMs > 0 ? config.freezeTimeoutMs : DEFAULT_FREEZE_TIMEOUT_MS;
      instance.holdRepeat = config.holdRepeat;
   }

   public static void saveModConfig() {
      saveTo(path());
   }

   private static void saveTo(Path file) {
      try {
         Files.writeString(file, GSON.toJson(getInstance()));
      } catch (IOException e) {
         LumenInventory.LOGGER.error("Could not write {}", file, e);
      }
   }

   public boolean isEnabled() {
      return enabled;
   }

   public void setEnabled(boolean enabled) {
      this.enabled = enabled;
   }

   /** Right click on a recipe counts, with the module on. */
   public boolean rightClickActive() {
      return enabled && enableRightClick;
   }

   public boolean freezeActive() {
      return enabled && freezeLayout;
   }

   public boolean holdRepeatActive() {
      return enabled && holdRepeat;
   }

   public boolean isEnableStonecutter() {
      return enableStonecutter;
   }

   public void setEnableStonecutter(boolean enableStonecutter) {
      this.enableStonecutter = enableStonecutter;
   }

   public boolean isEnableLeftClick() {
      return enableLeftClick;
   }

   public void setEnableLeftClick(boolean enableLeftClick) {
      this.enableLeftClick = enableLeftClick;
   }

   public boolean isEnableRightClick() {
      return enableRightClick;
   }

   public void setEnableRightClick(boolean enableRightClick) {
      this.enableRightClick = enableRightClick;
   }

   public boolean isAlwaysOn() {
      return alwaysOn;
   }

   public void setAlwaysOn(boolean alwaysOn) {
      this.alwaysOn = alwaysOn;
   }

   public boolean isAltHold() {
      return altHold;
   }

   public void setAltHold(boolean altHold) {
      this.altHold = altHold;
   }

   public boolean isCtrlHold() {
      return ctrlHold;
   }

   public void setCtrlHold(boolean ctrlHold) {
      this.ctrlHold = ctrlHold;
   }

   public boolean isDropEnable() {
      return dropEnable;
   }

   public void setDropEnable(boolean dropEnable) {
      this.dropEnable = dropEnable;
   }

   public int getRepeatDelay() {
      return repeatDelay;
   }

   public void setRepeatDelay(int repeatDelay) {
      this.repeatDelay = repeatDelay;
   }

   public int getRepeatInterval() {
      return repeatInterval;
   }

   public void setRepeatInterval(int repeatInterval) {
      this.repeatInterval = repeatInterval;
   }

   public boolean isDebugLogging() {
      return debugLogging;
   }

   public void setDebugLogging(boolean debugLogging) {
      this.debugLogging = debugLogging;
   }

   public int getToggleHoldKeycode() {
      return toggleHoldKeycode;
   }

   public void setToggleHoldKeycode(int toggleHoldKeycode) {
      this.toggleHoldKeycode = toggleHoldKeycode;
   }

   public int getRepeatLastKeycode() {
      return repeatLastKeycode;
   }

   public void setRepeatLastKeycode(int repeatLastKeycode) {
      this.repeatLastKeycode = repeatLastKeycode;
   }

   public boolean isFreezeLayout() {
      return freezeLayout;
   }

   public void setFreezeLayout(boolean freezeLayout) {
      this.freezeLayout = freezeLayout;
   }

   public int getFreezeTimeoutMs() {
      return freezeTimeoutMs;
   }

   public void setFreezeTimeoutMs(int freezeTimeoutMs) {
      this.freezeTimeoutMs = freezeTimeoutMs;
   }

   public boolean isHoldRepeat() {
      return holdRepeat;
   }

   public void setHoldRepeat(boolean holdRepeat) {
      this.holdRepeat = holdRepeat;
   }
}
