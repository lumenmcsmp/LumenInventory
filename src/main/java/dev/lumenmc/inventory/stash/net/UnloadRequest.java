package dev.lumenmc.inventory.stash.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: empty the full shulkers of the inventory into the open chest. {@code lockedMask} bit i = inventory slot i is protected. */
public record UnloadRequest(long lockedMask) implements CustomPacketPayload {
    public static final Type<UnloadRequest> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "stash_unload_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, UnloadRequest> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, UnloadRequest::lockedMask,
            UnloadRequest::new);

    @Override
    public Type<UnloadRequest> type() {
        return TYPE;
    }
}
