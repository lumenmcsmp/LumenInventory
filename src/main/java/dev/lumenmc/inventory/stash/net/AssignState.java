package dev.lumenmc.inventory.stash.net;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** S2C: the rules of one chest. {@code containerId} is the window that shows it, or -1 when answering an edit. */
public record AssignState(int containerId, BlockPos pos, RuleData global, RuleData personal) implements CustomPacketPayload {
    public static final Type<AssignState> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "assign_state_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AssignState> CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, AssignState::containerId,
            BlockPos.STREAM_CODEC, AssignState::pos,
            RuleData.CODEC, AssignState::global,
            RuleData.CODEC, AssignState::personal,
            AssignState::new);

    @Override
    public Type<AssignState> type() {
        return TYPE;
    }
}
