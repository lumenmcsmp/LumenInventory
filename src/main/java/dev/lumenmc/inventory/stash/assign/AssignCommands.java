package dev.lumenmc.inventory.stash.assign;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.lumenmc.inventory.stash.Lang;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** {@code /lumenstashrange assign|unassign|icon|name|list|remove}: for every player, on the container they are looking at. */
public final class AssignCommands {
    private static final int LIST_MAX = 30;

    private AssignCommands() {}

    private interface Action {
        void run(CommandContext<CommandSourceStack> ctx, ServerPlayer player, boolean global) throws CommandSyntaxException;
    }

    public static void add(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(scoped("assign", scope -> scope
                .then(Commands.literal("hand").executes(ctx -> run(ctx, scope, (c, p, g) -> held(p, g, Assignments.Op.ADD))))
                .then(Commands.literal("contents").executes(ctx -> run(ctx, scope, (c, p, g) -> edit(p, g, Assignments.Op.CONTENTS, ""))))
                .then(item().executes(ctx -> run(ctx, scope, (c, p, g) -> edit(p, g, Assignments.Op.ADD, id(c)))))));
        root.then(scoped("unassign", scope -> scope
                .then(Commands.literal("all").executes(ctx -> run(ctx, scope, (c, p, g) -> edit(p, g, Assignments.Op.CLEAR, ""))))
                .then(item().executes(ctx -> run(ctx, scope, (c, p, g) -> edit(p, g, Assignments.Op.REMOVE, id(c)))))));
        root.then(scoped("icon", scope -> scope
                .then(Commands.literal("hand").executes(ctx -> run(ctx, scope, (c, p, g) -> held(p, g, Assignments.Op.ICON))))
                .then(Commands.literal("clear").executes(ctx -> run(ctx, scope, (c, p, g) -> edit(p, g, Assignments.Op.ICON, ""))))
                .then(item().executes(ctx -> run(ctx, scope, (c, p, g) -> edit(p, g, Assignments.Op.ICON, id(c)))))));
        root.then(scoped("name", scope -> scope
                .then(Commands.literal("clear").executes(ctx -> run(ctx, scope, (c, p, g) -> edit(p, g, Assignments.Op.NAME, ""))))
                .then(Commands.argument("text", StringArgumentType.greedyString()).executes(ctx ->
                        run(ctx, scope, (c, p, g) -> edit(p, g, Assignments.Op.NAME, StringArgumentType.getString(c, "text")))))));
        root.then(scoped("remove", scope -> scope.then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(ctx ->
                run(ctx, scope, (c, p, g) -> tell(p, Assignments.remove(p, BlockPosArgument.getBlockPos(c, "pos"), g)))))));
        root.then(Commands.literal("list").executes(ctx -> list(ctx.getSource().getPlayerOrException())));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Identifier> item() {
        return Commands.argument("item", IdentifierArgument.id())
                .suggests((ctx, b) -> SharedSuggestionProvider.suggestResource(BuiltInRegistries.ITEM.keySet(), b));
    }

    private static String id(CommandContext<CommandSourceStack> ctx) {
        return ctx.getArgument("item", Identifier.class).toString();
    }

    private static LiteralArgumentBuilder<CommandSourceStack> scoped(String name,
                                                                     java.util.function.Consumer<LiteralArgumentBuilder<CommandSourceStack>> body) {
        LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal(name);
        for (String scope : new String[]{"personal", "global"}) {
            LiteralArgumentBuilder<CommandSourceStack> s = Commands.literal(scope);
            body.accept(s);
            command.then(s);
        }
        return command;
    }

    private static int run(CommandContext<CommandSourceStack> ctx, LiteralArgumentBuilder<CommandSourceStack> scope, Action action)
            throws CommandSyntaxException {
        action.run(ctx, ctx.getSource().getPlayerOrException(), scope.getLiteral().equals("global"));
        return 1;
    }

    private static void held(ServerPlayer p, boolean global, Assignments.Op op) {
        ItemStack hand = p.getMainHandItem();
        if (hand.isEmpty()) tell(p, Assignments.Status.BAD_ITEM);
        else edit(p, global, op, BuiltInRegistries.ITEM.getKey(hand.getItem()).toString());
    }

    private static void edit(ServerPlayer p, boolean global, Assignments.Op op, String value) {
        HitResult hit = p.pick(p.blockInteractionRange() + 1, 1f, false);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) {
            tell(p, Assignments.Status.NOT_A_CONTAINER);
            return;
        }
        Assignments.Status status = Assignments.edit(p, block.getBlockPos(), global, op, value);
        tell(p, status);
        if (status == Assignments.Status.OK) describe(p, block.getBlockPos(), global);
    }

    static void tell(ServerPlayer p, Assignments.Status status) {
        p.sendSystemMessage(text(p, "lumenstashrange.assign." + status.name().toLowerCase(Locale.ROOT)));
    }

    private static Component text(ServerPlayer p, String key, Object... args) {
        return Lang.text(p.clientInformation().language(), key, args);
    }

    /** "Iron Ingot, Gold Ingot" in the reader's language; "+n" past eight. */
    public static Component names(List<String> ids) {
        MutableComponent out = Component.empty();
        int n = 0;
        for (String raw : ids) {
            if (n == 8) return out.append(" +" + (ids.size() - 8));
            Identifier id = Identifier.tryParse(raw);
            Component name = id != null && BuiltInRegistries.ITEM.containsKey(id)
                    ? Component.translatable(BuiltInRegistries.ITEM.getValue(id).getDescriptionId()) : Component.literal(raw);
            out.append(n++ == 0 ? Component.empty() : Component.literal(", ")).append(name);
        }
        return out;
    }

    private static void describe(ServerPlayer p, BlockPos pos, boolean global) {
        Assignments.Site at = Assignments.site(p.level(), pos);
        if (at == null) return;
        AssignmentStore.Chest c = Assignments.entry(Assignments.store(p.level().getServer()), Assignments.dimension(p.level()), at);
        AssignmentStore.Rule r = c == null ? null : c.rule(global ? null : p.getUUID().toString());
        if (r != null) line(p, c, r, global);
    }

    private static void line(ServerPlayer p, AssignmentStore.Chest c, AssignmentStore.Rule r, boolean global) {
        String where = c.x + " " + c.y + " " + c.z + (c.dim.equals("minecraft:overworld") ? "" : " " + c.dim);
        MutableComponent line = Component.empty().append(text(p, global ? "lumenstashrange.assign.global" : "lumenstashrange.assign.personal"))
                .append(" " + where);
        if (!r.name.isEmpty()) line.append(" \"" + r.name + "\"");
        if (!r.items.isEmpty()) line.append(": ").append(names(r.items));
        if (!r.icon.isEmpty()) line.append(" [").append(names(List.of(r.icon))).append("]");
        if (c.missing) line.append(" ").append(text(p, "lumenstashrange.assign.gone"));
        p.sendSystemMessage(line);
    }

    private static int list(ServerPlayer p) {
        AssignmentStore s = Assignments.refresh(p.level().getServer());
        if (s.broken()) {
            tell(p, Assignments.Status.BROKEN);
            return 0;
        }
        int shown = 0, total = 0;
        // nearest first, other dimensions last
        String dim = Assignments.dimension(p.level());
        List<AssignmentStore.Chest> sorted = new java.util.ArrayList<>(s.chests());
        sorted.sort(java.util.Comparator.comparingDouble(c -> c.dim.equals(dim)
                ? p.position().distanceToSqr(c.x, c.y, c.z) : Double.MAX_VALUE));
        for (AssignmentStore.Chest c : sorted) {
            for (boolean global : new boolean[]{false, true}) {
                AssignmentStore.Rule r = c.rule(global ? null : p.getUUID().toString());
                if (r == null) continue;
                total++;
                if (shown < LIST_MAX) {
                    line(p, c, r, global);
                    shown++;
                }
            }
        }
        if (total == 0) p.sendSystemMessage(text(p, "lumenstashrange.assign.none"));
        else if (total > shown) p.sendSystemMessage(text(p, "lumenstashrange.assign.more", total - shown));
        return total;
    }
}
