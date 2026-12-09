package dev.lumenmc.inventory.chest.gui;

import dev.lumenmc.inventory.chest.data.ClientConfig;
import dev.lumenmc.inventory.chest.data.Lang;
import dev.lumenmc.inventory.chest.net.ProgressPayload;
import dev.lumenmc.ui.feedback.Toasts;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Builds and shows the pop-up that reports how a run ended (a LumenUI toast). */
public final class ResultToast {
    private ResultToast() {
    }

    public static void show(Minecraft mc, ProgressPayload p) {
        if (!ClientConfig.get().showToast) return;
        Component title = Lang.t("toast.title");
        Component text = Component.literal(ResultText.message(p));
        if (p.itemsMoved() == 0 || p.leftover() > 0) Toasts.warn(title, text);
        else Toasts.success(title, text);
    }
}
