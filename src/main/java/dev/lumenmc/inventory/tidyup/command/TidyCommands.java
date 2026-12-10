package dev.lumenmc.inventory.tidyup.command;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.lumenmc.inventory.tidyup.TidyUpModule;
import dev.lumenmc.inventory.tidyup.logic.Op;
import dev.lumenmc.inventory.tidyup.net.OpRequest;
import dev.lumenmc.inventory.tidyup.server.ServerConfig;
import java.util.List;
import dev.lumenmc.inventory.core.Msg;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.InventoryMenu;

/**
 * /lumentidyup sort|fill|restock|transfer work for any player on the menu they have open (for players without the client
 * mod, no locks apply). /lumentidyup reload|show|enabled|cooldown are for operators (permission level 2).
 */
public final class TidyCommands {
    private TidyCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("lumentidyup");
        root.then(op("sort", Op.SORT)).then(op("fill", Op.STACK_FILL)).then(op("restock", Op.RESTOCK)).then(op("transfer", Op.TRANSFER));
        LiteralArgumentBuilder<CommandSourceStack> admin = Commands.literal("admin")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
        admin.then(Commands.literal("reload").executes(ctx -> {
            ServerConfig.load();
            ctx.getSource().sendSuccess(() -> Msg.cmd(ctx.getSource(), "reloaded"), true);
            return 1;
        }));
        admin.then(Commands.literal("show").executes(ctx -> {
            ServerConfig c = ServerConfig.get();
            ctx.getSource().sendSuccess(() -> Component.literal("enabled = " + c.enabled + ", cooldownTicks = " + c.cooldownTicks
                    + ", blockedMenus = " + c.blockedMenus.size() + ", backpackRefill = " + c.backpackRefill
                    + ", backpackRefillShulkers = " + c.backpackRefillShulkers + ", backpackRefillOnAction = " + c.backpackRefillOnAction), false);
            return 1;
        }));
        admin.then(Commands.literal("enabled").then(Commands.argument("value", BoolArgumentType.bool()).executes(ctx -> {
            ServerConfig.get().enabled = BoolArgumentType.getBool(ctx, "value");
            ServerConfig.save();
            ctx.getSource().sendSuccess(() -> Component.literal("enabled = " + ServerConfig.get().enabled), true);
            return 1;
        })));
        admin.then(Commands.literal("cooldown").then(Commands.argument("ticks", IntegerArgumentType.integer(0, 200)).executes(ctx -> {
            ServerConfig.get().cooldownTicks = IntegerArgumentType.getInteger(ctx, "ticks");
            ServerConfig.save();
            ctx.getSource().sendSuccess(() -> Component.literal("cooldownTicks = " + ServerConfig.get().cooldownTicks), true);
            return 1;
        })));
        admin.then(Commands.literal("backpackrefill").then(Commands.argument("value", BoolArgumentType.bool()).executes(ctx -> {
            ServerConfig.get().backpackRefill = BoolArgumentType.getBool(ctx, "value");
            ServerConfig.save();
            ctx.getSource().sendSuccess(() -> Msg.of(ctx.getSource(), "lumentidyup.admin.backpack_refill", Msg.yesNo(ctx.getSource(), ServerConfig.get().backpackRefill)), true);
            return 1;
        })));
        return root.then(admin);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> op(String name, Op op) {
        return Commands.literal(name).executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            // container side if a real container is open, otherwise the player's inventory
            int scope = p.containerMenu instanceof InventoryMenu ? 1 : 0;
            if (op != Op.SORT && scope == 1 && !(dev.lumenmc.inventory.core.backpack.BackpackBridge.loaded() && (op == Op.STACK_FILL || op == Op.RESTOCK))) {
                ctx.getSource().sendFailure(Msg.cmd(ctx.getSource(), "open_container"));
                return 0;
            }
            TidyUpModule.handle(p, request(p, op, scope));
            return 1;
        });
    }

    /** The request a command stands for: no client options, but the locks a client with the mod reported (none otherwise). */
    public static OpRequest request(ServerPlayer p, Op op, int scope) {
        return new OpRequest(p.containerMenu.containerId, op.id, scope, 0, dev.lumenmc.inventory.tidyup.server.LockMasks.get(p.getUUID()),
                List.of(), List.of(), List.of(), List.of());
    }
}
