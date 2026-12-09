package dev.lumenmc.inventory.core;

import dev.lumenmc.inventory.stash.Lang;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Command replies in the language of whoever ran the command, also for players without the client mod. */
public final class Msg {
    private Msg() {}

    private static String language(CommandSourceStack source) {
        ServerPlayer p = source.getPlayer();
        return p == null ? "en_us" : p.clientInformation().language();
    }

    public static Component of(CommandSourceStack source, String key, Object... args) {
        return Lang.text(language(source), key, args);
    }

    /** A command message: {@code lumeninventory.cmd.<name>}. */
    public static Component cmd(CommandSourceStack source, String name, Object... args) {
        return of(source, "lumeninventory.cmd." + name, args);
    }

    public static Component yesNo(CommandSourceStack source, boolean value) {
        return cmd(source, value ? "yes" : "no");
    }
}
