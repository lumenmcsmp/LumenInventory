package dev.lumenmc.inventory.stash.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: one request does the whole job. {@code lockedMask} bit i = inventory slot i is protected. */
public record StashRequest(int mode, long lockedMask, String itemId) implements CustomPacketPayload {
    public static final Type<StashRequest> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "stash_request_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StashRequest> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StashRequest::mode,
            ByteBufCodecs.VAR_LONG, StashRequest::lockedMask,
            ByteBufCodecs.stringUtf8(128), StashRequest::itemId,
            StashRequest::new);

    @Override
    public Type<StashRequest> type() {
        return TYPE;
    }
}
