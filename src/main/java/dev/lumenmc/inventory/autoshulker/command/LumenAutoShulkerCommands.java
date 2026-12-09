package dev.lumenmc.inventory.autoshulker.command;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.lumenmc.inventory.autoshulker.server.ServerConfig;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

/** /autoshulker show | reload | set <enabled|autoPickup|shiftClick|useBackpackShulkers|backpackFirst|peelStacks> <bool> | dimension add|remove <id>, for operators. */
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
        return Commands.literal("autoshulker")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("reload").executes(ctx -> {
                    if (!ServerConfig.load()) {
                        ctx.getSource().sendFailure(Component.literal("LumenAutoShulker config is broken, kept the current settings and left the file untouched. See the log."));
                        return 0;
                    }
                    ctx.getSource().sendSuccess(() -> Component.literal("LumenAutoShulker config reloaded."), true);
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
                                        ctx.getSource().sendFailure(Component.literal("Unknown option '" + o + "'."));
                                        return 0;
                                    }
                                    boolean v = BoolArgumentType.getBool(ctx, "value");
                                    put(ServerConfig.get(), o, v);
                                    if (!ServerConfig.save()) {
                                        ctx.getSource().sendFailure(Component.literal("Applied until restart, but the config file is broken so it was NOT saved. Fix it and run /autoshulker reload."));
                                        return 0;
                                    }
                                    ctx.getSource().sendSuccess(() -> Component.literal("Saved: " + o + " = " + v), true);
                                    return 1;
                                }))))
                .then(Commands.literal("dimension")
                        .then(Commands.literal("add").then(Commands.argument("id", StringArgumentType.word()).executes(ctx -> {
                            String id = StringArgumentType.getString(ctx, "id");
                            if (!ServerConfig.get().disabledDimensions.contains(id)) ServerConfig.get().disabledDimensions.add(id);
                            if (!ServerConfig.save()) {
                                ctx.getSource().sendFailure(Component.literal("Applied until restart, but the config file is broken so it was NOT saved."));
                                return 0;
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal("Disabled in " + id), true);
                            return 1;
                        })))
                        .then(Commands.literal("remove").then(Commands.argument("id", StringArgumentType.word()).executes(ctx -> {
                            String id = StringArgumentType.getString(ctx, "id");
                            ServerConfig.get().disabledDimensions.remove(id);
                            if (!ServerConfig.save()) {
                                ctx.getSource().sendFailure(Component.literal("Applied until restart, but the config file is broken so it was NOT saved."));
                                return 0;
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal("Enabled again in " + id), true);
                            return 1;
                        }))));
    }
}
