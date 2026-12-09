package dev.lumenmc.inventory.chest.gui;

import dev.lumenmc.inventory.chest.data.Lang;
import dev.lumenmc.inventory.chest.net.ProgressPayload;

/** The text that says how a run ended. No LumenUI types, so it also works when the library is not installed. */
public final class ResultText {
    private ResultText() {
    }

    /** Plain text of the toast: what moved, whether it ran out of room, and whether items were mixed. */
    public static String message(ProgressPayload p) {
        StringBuilder sb = new StringBuilder();
        if (p.itemsMoved() == 0) {
            sb.append(Lang.s(p.state() == ProgressPayload.CANCELLED ? "toast.cancelled_none"
                    : p.shulkers() == 0 && p.leftover() == 0 && p.state() == ProgressPayload.NO_SPACE
                    ? "toast.no_shulkers" : "toast.nothing"));
            if (p.leftover() > 0) sb.append('\n').append(Lang.s("toast.no_space", p.leftover()));
            return sb.toString();
        }
        sb.append(Lang.s(p.state() == ProgressPayload.CANCELLED ? "toast.cancelled" : "toast.moved",
                p.itemsMoved(), p.chests(), p.shulkers()));
        if (p.leftover() > 0) sb.append('\n').append(Lang.s("toast.no_space", p.leftover()));
        sb.append('\n').append(Lang.s(p.mixed() ? "toast.mixed" : "toast.not_mixed"));
        return sb.toString();
    }
}
