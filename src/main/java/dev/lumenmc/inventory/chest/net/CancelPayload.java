package dev.lumenmc.inventory.chest.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: cancel the running job. */
public record CancelPayload() implements CustomPacketPayload {
    public static final Type<CancelPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "chest_cancel_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CancelPayload> CODEC =
            StreamCodec.unit(new CancelPayload());

    @Override
    public Type<CancelPayload> type() {
        return TYPE;
    }
}
