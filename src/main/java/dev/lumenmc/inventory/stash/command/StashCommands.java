package dev.lumenmc.inventory.stash.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.lumenmc.inventory.stash.StashModule;
import dev.lumenmc.inventory.core.ConfigEditor;
import dev.lumenmc.inventory.stash.data.StashConfig;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

/** /stashrange reload | show | get <option> | set <option> <value>, for operators (permission level 2). */
public final class StashCommands {
    private StashCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("stashrange")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("reload").executes(ctx -> {
                    if (!StashConfig.load()) {
                        ctx.getSource().sendFailure(Component.literal("config/lumeninventory/stashrange.json is broken (see the log); it was not touched."));
                        return 0;
                    }
                    StashModule.broadcastInfo(ctx.getSource().getServer());
                    ctx.getSource().sendSuccess(() -> Component.literal("LumenStashRange config reloaded."), true);
                    return 1;
                }))
                .then(Commands.literal("show").executes(ctx -> {
                    StashConfig cfg = StashConfig.get();
                    for (String name : ConfigEditor.options(StashConfig.class)) {
                        String line = name + " = " + ConfigEditor.get(cfg, name);
                        ctx.getSource().sendSuccess(() -> Component.literal(line), false);
                    }
                    return 1;
                }))
                .then(Commands.literal("get")
                        .then(Commands.argument("option", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(ConfigEditor.options(StashConfig.class), b))
                                .executes(ctx -> {
                                    String name = StringArgumentType.getString(ctx, "option");
                                    String value = ConfigEditor.get(StashConfig.get(), name);
                                    if (value == null) {
                                        ctx.getSource().sendFailure(Component.literal("Unknown option '" + name + "'."));
                                        return 0;
                                    }
                                    ctx.getSource().sendSuccess(() -> Component.literal(name + " = " + value), false);
                                    return 1;
                                })))
                .then(Commands.literal("set")
                        .then(Commands.argument("option", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(ConfigEditor.options(StashConfig.class), b))
                                .then(Commands.argument("value", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            if (StashConfig.fileBroken()) {
                                                ctx.getSource().sendFailure(Component.literal(
                                                        "config/lumeninventory/stashrange.json is broken: fix it and run /stashrange reload first."));
                                                return 0;
                                            }
                                            StashConfig cfg = StashConfig.get();
                                            ConfigEditor.Result r = ConfigEditor.set(cfg, StringArgumentType.getString(ctx, "option"),
                                                    StringArgumentType.getString(ctx, "value"));
                                            if (!r.ok()) {
                                                ctx.getSource().sendFailure(Component.literal(r.message()));
                                                return 0;
                                            }
                                            cfg.clamp();
                                            StashConfig.save();
                                            StashModule.broadcastInfo(ctx.getSource().getServer());
                                            ctx.getSource().sendSuccess(() -> Component.literal("Saved: " + r.message()), true);
                                            return 1;
                                        }))));
    }
}
