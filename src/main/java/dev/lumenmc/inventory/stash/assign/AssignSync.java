package dev.lumenmc.inventory.stash.assign;

import dev.lumenmc.inventory.stash.data.StashConfig;
import dev.lumenmc.inventory.stash.logic.Unloadable;
import dev.lumenmc.inventory.stash.net.AssignEdit;
import dev.lumenmc.inventory.stash.net.AssignLabels;
import dev.lumenmc.inventory.stash.net.AssignState;
import dev.lumenmc.inventory.stash.net.RuleData;
import dev.lumenmc.inventory.mixin.CompoundContainerAccessor;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Packets and events of the assignments. Only clients with the mod are sent anything. */
public final class AssignSync {
    private static boolean dirtyLabels;

    private AssignSync() {}

    public static void init() {
        PayloadTypeRegistry.clientboundPlay().register(AssignState.TYPE, AssignState.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(AssignLabels.TYPE, AssignLabels.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(AssignEdit.TYPE, AssignEdit.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(AssignEdit.TYPE, (payload, context) -> context.server().execute(() -> {
            ServerPlayer p = context.player();
            if (!p.isAlive() || p.hasDisconnected() || payload.op() < 0 || payload.op() >= Assignments.Op.values().length) return;
            Assignments.Status status = Assignments.edit(p, payload.pos(), payload.global(), Assignments.Op.values()[payload.op()], payload.value());
            if (status != Assignments.Status.OK && status != Assignments.Status.NOTHING) AssignCommands.tell(p, status);
            send(p, -1, payload.pos());
        }));
        // labels go out once per tick however many edits there were
        Assignments.onChange(server -> dirtyLabels = true);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!dirtyLabels) return;
            dirtyLabels = false;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) sendLabels(p);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sendLabels(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Assignments.forget(handler.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STARTED.register(Assignments::store);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> Assignments.unload());
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            MinecraftServer server = level.getServer();
            if (server != null && be instanceof Container
                    && Assignments.store(server).find(Assignments.dimension(level), pos.getX(), pos.getY(), pos.getZ()) != null) {
                Assignments.refresh(server);
                dirtyLabels = true;
            }
        });
    }

    /** Where the container behind an open window stands, or null. */
    private static BlockPos positionOf(Container c) {
        if (c instanceof BlockEntity be) return be.getBlockPos();
        if (c instanceof CompoundContainer) return positionOf(((CompoundContainerAccessor) c).lumeninventory$first());
        return null;
    }

    /** A chest, barrel or shulker box window opened: tells a client with the mod what is assigned to it. */
    public static void windowOpened(ServerPlayer p) {
        Container c = Unloadable.of(p.containerMenu);
        BlockPos pos = c == null ? null : positionOf(c);
        if (pos != null) send(p, p.containerMenu.containerId, pos);
    }

    private static void send(ServerPlayer p, int containerId, BlockPos pos) {
        if (!StashConfig.get().assignments || !ServerPlayNetworking.canSend(p, AssignState.TYPE)) return;
        AssignmentStore s = Assignments.refresh(p.level().getServer());
        Assignments.Site at = Assignments.site(p.level(), pos);
        if (s.broken() || at == null || !Assignments.mayOpen(p, p.level(), at)) return;
        AssignmentStore.Chest chest = Assignments.entry(s, Assignments.dimension(p.level()), at);
        ServerPlayNetworking.send(p, new AssignState(containerId, at.pos(),
                data(chest == null ? null : chest.global),
                data(chest == null ? null : chest.rule(p.getUUID().toString()))));
    }

    private static RuleData data(AssignmentStore.Rule r) {
        return r == null ? RuleData.NONE : new RuleData(List.copyOf(r.items), r.icon, r.name);
    }

    private static void sendLabels(ServerPlayer p) {
        if (!ServerPlayNetworking.canSend(p, AssignLabels.TYPE)) return;
        ServerPlayNetworking.send(p, new AssignLabels(labels(p)));
    }

    /** The icon and name of every assigned chest as this player sees it: their own rule first, then the global one. */
    public static List<AssignLabels.Label> labels(ServerPlayer p) {
        List<AssignLabels.Label> out = new ArrayList<>();
        if (!StashConfig.get().assignments) return out;
        for (AssignmentStore.Chest c : Assignments.store(p.level().getServer()).chests()) {
            AssignmentStore.Rule own = c.rule(p.getUUID().toString());
            String icon = own != null && !own.icon.isEmpty() ? own.icon : c.global != null ? c.global.icon : "";
            String name = own != null && !own.name.isEmpty() ? own.name : c.global != null ? c.global.name : "";
            if (c.missing || icon.isEmpty() && name.isEmpty() || out.size() + 2 > AssignLabels.MAX) continue;
            out.add(new AssignLabels.Label(c.dim, new BlockPos(c.x, c.y, c.z), icon, name));
            if (c.other != null) out.add(new AssignLabels.Label(c.dim, new BlockPos(c.other[0], c.other[1], c.other[2]), icon, name));
        }
        return out;
    }
}
