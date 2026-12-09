package dev.lumenmc.inventory.tidyup.net;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S: one packet = one whole operation on the player's open menu.
 * {@code scope}: 0 = container side, 1 = player inventory (rows only), 2 = player inventory incl. hotbar,
 * 3 = container side with the hotbar counted as a destination.
 * For STACK_FILL / RESTOCK / TRANSFER the scope is the SOURCE side; items go to the other side.
 * {@code lockedMask}: bit i = player container slot i is locked (0-35, bit 36 = offhand).
 * {@code ignoredSlots}: menu slot indexes the policy asks us to leave alone.
 * {@code useShulkers}: loose items go into shulkers that already hold them (never the other way round);
 * {@code shulkerExcludeUniform}: leave shulkers full of one item alone; {@code sortInside}: sort what shulkers hold.
 * {@code unloadShulkers}: opt-in exception, fill/restock from the container side also take items out of the
 * container's shulkers (only what fits, boxes stay); {@code containerId}: the menu id the client was looking at, so a stale request is dropped.
 */
public record OpRequest(int containerId, int op, int scope, int order, long lockedMask,
                        List<Integer> ignoredSlots, List<String> startItems, List<String> endItems, List<String> rules,
                        boolean useShulkers, boolean shulkerExcludeUniform, boolean sortInside, boolean unloadShulkers)
        implements CustomPacketPayload {
    public static final Type<OpRequest> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "tidyup_request_v1"));
    private static final StreamCodec<io.netty.buffer.ByteBuf, List<String>> STR_LIST_64 = ByteBufCodecs.stringUtf8(128).apply(ByteBufCodecs.list(64));

    /** Written by hand: vanilla's composite codec stops at 12 fields. */
    public static final StreamCodec<RegistryFriendlyByteBuf, OpRequest> CODEC = StreamCodec.of(OpRequest::write, OpRequest::read);

    private static void write(RegistryFriendlyByteBuf b, OpRequest r) {
        ByteBufCodecs.VAR_INT.encode(b, r.containerId);
        ByteBufCodecs.VAR_INT.encode(b, r.op);
        ByteBufCodecs.VAR_INT.encode(b, r.scope);
        ByteBufCodecs.VAR_INT.encode(b, r.order);
        ByteBufCodecs.VAR_LONG.encode(b, r.lockedMask);
        ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(256)).encode(b, r.ignoredSlots);
        STR_LIST_64.encode(b, r.startItems);
        STR_LIST_64.encode(b, r.endItems);
        ByteBufCodecs.stringUtf8(160).apply(ByteBufCodecs.list(128)).encode(b, r.rules);
        b.writeBoolean(r.useShulkers);
        b.writeBoolean(r.shulkerExcludeUniform);
        b.writeBoolean(r.sortInside);
        b.writeBoolean(r.unloadShulkers);
    }

    private static OpRequest read(RegistryFriendlyByteBuf b) {
        int containerId = ByteBufCodecs.VAR_INT.decode(b), op = ByteBufCodecs.VAR_INT.decode(b);
        int scope = ByteBufCodecs.VAR_INT.decode(b), order = ByteBufCodecs.VAR_INT.decode(b);
        long mask = ByteBufCodecs.VAR_LONG.decode(b);
        List<Integer> ignored = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(256)).decode(b);
        List<String> start = STR_LIST_64.decode(b), end = STR_LIST_64.decode(b);
        List<String> rules = ByteBufCodecs.stringUtf8(160).apply(ByteBufCodecs.list(128)).decode(b);
        return new OpRequest(containerId, op, scope, order, mask, ignored, start, end, rules,
                b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readBoolean());
    }

    /** Same without the unload flag (off). */
    public OpRequest(int containerId, int op, int scope, int order, long lockedMask,
                     List<Integer> ignoredSlots, List<String> startItems, List<String> endItems, List<String> rules,
                     boolean useShulkers, boolean shulkerExcludeUniform, boolean sortInside) {
        this(containerId, op, scope, order, lockedMask, ignoredSlots, startItems, endItems, rules, useShulkers, shulkerExcludeUniform, sortInside, false);
    }

    /** Request without the shulker pre-step. */
    public OpRequest(int containerId, int op, int scope, int order, long lockedMask,
                     List<Integer> ignoredSlots, List<String> startItems, List<String> endItems, List<String> rules) {
        this(containerId, op, scope, order, lockedMask, ignoredSlots, startItems, endItems, rules, false, false, false);
    }

    @Override
    public Type<OpRequest> type() { return TYPE; }
}
