package dev.lumenmc.inventory.stash.net;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;

/** S2C: what the server decided. The client only renders it. */
public record StashResult(int mode, int itemsMoved, int containers, List<BlockPos> touched, int found, int range)
        implements CustomPacketPayload {
    public static final Type<StashResult> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "stash_result_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StashResult> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StashResult::mode,
            ByteBufCodecs.VAR_INT, StashResult::itemsMoved,
            ByteBufCodecs.VAR_INT, StashResult::containers,
            BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(64)), StashResult::touched,
            ByteBufCodecs.VAR_INT, StashResult::found,
            ByteBufCodecs.VAR_INT, StashResult::range,
            StashResult::new);

    /**
     * Translation key that says what happened. When nothing moved it says why: no containers in range, or containers
     * found but nothing matched (for restock that usually means no partial stacks to top up).
     */
    public String messageKey() {
        if (itemsMoved > 0) return mode == 0 ? "lumenstashrange.stacked" : "lumenstashrange.restocked";
        if (found == 0) return "lumenstashrange.no_containers";
        return mode == 0 ? "lumenstashrange.nothing_stack" : "lumenstashrange.nothing_restock";
    }

    /** Translation arguments for {@link #messageKey()}. */
    public Object[] messageArgs() {
        return itemsMoved > 0 ? new Object[]{itemsMoved, containers} : new Object[]{range};
    }

    @Override
    public Type<StashResult> type() {
        return TYPE;
    }
}
