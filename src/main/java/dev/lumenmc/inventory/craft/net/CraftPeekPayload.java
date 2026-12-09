package dev.lumenmc.inventory.craft.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: a crafting window is open, tell me what else it could use. */
public record CraftPeekPayload(int containerId) implements CustomPacketPayload {
    public static final Type<CraftPeekPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "craft_peek_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CraftPeekPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CraftPeekPayload::containerId, CraftPeekPayload::new);

    @Override
    public Type<CraftPeekPayload> type() {
        return TYPE;
    }
}
