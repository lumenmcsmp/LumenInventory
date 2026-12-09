package dev.lumenmc.inventory.stash.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C: the window with this id is a placed chest, barrel or shulker box, so the unload button belongs on it. The client cannot
 * tell by itself: an ender chest or a backpack looks the same there.
 */
public record UnloadAllowed(int containerId) implements CustomPacketPayload {
    public static final Type<UnloadAllowed> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "stash_unloadable_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, UnloadAllowed> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, UnloadAllowed::containerId,
            UnloadAllowed::new);

    @Override
    public Type<UnloadAllowed> type() {
        return TYPE;
    }
}
