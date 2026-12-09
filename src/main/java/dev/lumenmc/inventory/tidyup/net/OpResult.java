package dev.lumenmc.inventory.tidyup.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** S2C: outcome of an operation. {@code status}: 0 ok, 1 nothing to do, 2 refused (policy/disabled/cooldown), 3 failed and rolled back. */
public record OpResult(int op, int status, int movedItems) implements CustomPacketPayload {
    public static final Type<OpResult> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "tidyup_result_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpResult> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, OpResult::op,
            ByteBufCodecs.VAR_INT, OpResult::status,
            ByteBufCodecs.VAR_INT, OpResult::movedItems,
            OpResult::new);

    @Override
    public Type<OpResult> type() { return TYPE; }
}
