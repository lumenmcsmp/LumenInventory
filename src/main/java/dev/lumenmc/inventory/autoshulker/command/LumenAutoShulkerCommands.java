package dev.lumenmc.inventory.autoshulker.command;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.lumenmc.inventory.autoshulker.server.ServerConfig;
import java.util.List;
import dev.lumenmc.inventory.core.Msg;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

/** /lumenautoshulker show | reload | set <enabled|autoPickup|shiftClick|useBackpackShulkers|backpackFirst|peelStacks> <bool> | dimension add|remove <id>, for operators. */
public final class LumenAutoShulkerCommands {
    private static final List<String> OPTIONS = List.of("enabled", "autoPickup", "shiftClick", "useBackpackShulkers", "backpackFirst", "peelStacks");

    private LumenAutoShulkerCommands() {}

    private static boolean get(ServerConfig c, String o) {
        return switch (o) {
            case "enabled" -> c.enabled; case "autoPickup" -> c.autoPickup; case "useBackpackShulkers" -> c.useBackpackShulkers;
            case "backpackFirst" -> c.backpackFirst; case "peelStacks" -> c.peelStacks; default -> c.shiftClick;
        };
    }

    private static void put(ServerConfig c, String o, boolean v) {
        switch (o) {
            case "enabled" -> c.enabled = v; case "autoPickup" -> c.autoPickup = v; case "useBackpackShulkers" -> c.useBackpackShulkers = v;
            case "backpackFirst" -> c.backpackFirst = v; case "peelStacks" -> c.peelStacks = v; default -> c.shiftClick = v;
        }
    }

    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("lumenautoshulker")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("reload").executes(ctx -> {
                    if (!ServerConfig.load()) {
                        ctx.getSource().sendFailure(Msg.cmd(ctx.getSource(), "broken_file", "config/lumeninventory/autoshulker-server.json"));
                        return 0;
                    }
                    ctx.getSource().sendSuccess(() -> Msg.cmd(ctx.getSource(), "reloaded"), true);
                    return 1;
                }))
                .then(Commands.literal("show").executes(ctx -> {
                    ServerConfig c = ServerConfig.get();
                    for (String o : OPTIONS) {
                        String line = o + " = " + get(c, o);
                        ctx.getSource().sendSuccess(() -> Component.literal(line), false);
                    }
                    String dims = "disabledDimensions = " + c.disabledDimensions;
                    ctx.getSource().sendSuccess(() -> Component.literal(dims), false);
                    return 1;
                }))
                .then(Commands.literal("set")
                        .then(Commands.argument("option", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(OPTIONS, b))
                                .then(Commands.argument("value", BoolArgumentType.bool()).executes(ctx -> {
                                    String o = StringArgumentType.getString(ctx, "option");
                                    if (!OPTIONS.contains(o)) {
                                        ctx.getSource().sendFailure(Msg.cmd(ctx.getSource(), "unknown_option", o));
                                        return 0;
                                    }
                                    boolean v = BoolArgumentType.getBool(ctx, "value");
                                    put(ServerConfig.get(), o, v);
                                    if (!ServerConfig.save()) {
                                        ctx.getSource().sendFailure(Msg.cmd(ctx.getSource(), "not_saved"));
                                        return 0;
                                    }
                                    ctx.getSource().sendSuccess(() -> Msg.cmd(ctx.getSource(), "saved", o + " = " + v), true);
                                    return 1;
                                }))))
                .then(Commands.literal("dimension")
                        .then(Commands.literal("add").then(Commands.argument("id", StringArgumentType.word()).executes(ctx -> {
                            String id = StringArgumentType.getString(ctx, "id");
                            if (!ServerConfig.get().disabledDimensions.contains(id)) ServerConfig.get().disabledDimensions.add(id);
                            if (!ServerConfig.save()) {
                                ctx.getSource().sendFailure(Msg.cmd(ctx.getSource(), "not_saved"));
                                return 0;
                            }
                            ctx.getSource().sendSuccess(() -> Msg.cmd(ctx.getSource(), "dimension_off", id), true);
                            return 1;
                        })))
                        .then(Commands.literal("remove").then(Commands.argument("id", StringArgumentType.word()).executes(ctx -> {
                            String id = StringArgumentType.getString(ctx, "id");
                            ServerConfig.get().disabledDimensions.remove(id);
                            if (!ServerConfig.save()) {
                                ctx.getSource().sendFailure(Msg.cmd(ctx.getSource(), "not_saved"));
                                return 0;
                            }
                            ctx.getSource().sendSuccess(() -> Msg.cmd(ctx.getSource(), "dimension_on", id), true);
                            return 1;
                        }))));
    }
}
