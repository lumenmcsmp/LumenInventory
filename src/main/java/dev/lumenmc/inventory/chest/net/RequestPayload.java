package dev.lumenmc.inventory.chest.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: start an organize job. Values are clamped server-side. */
public record RequestPayload(int mode, int radius, boolean mixOverflow, String include, String exclude) implements CustomPacketPayload {
    public static final Type<RequestPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "chest_request_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RequestPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RequestPayload::mode,
            ByteBufCodecs.VAR_INT, RequestPayload::radius,
            ByteBufCodecs.BOOL, RequestPayload::mixOverflow,
            ByteBufCodecs.stringUtf8(512), RequestPayload::include,
            ByteBufCodecs.stringUtf8(512), RequestPayload::exclude,
            RequestPayload::new);

    @Override
    public Type<RequestPayload> type() {
        return TYPE;
    }
}
