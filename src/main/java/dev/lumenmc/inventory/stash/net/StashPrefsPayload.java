package dev.lumenmc.inventory.stash.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: where this player's quick stack takes from, sent on join and when the options are saved. */
public record StashPrefsPayload(boolean backpack, boolean inventoryShulkers) implements CustomPacketPayload {
    public static final Type<StashPrefsPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "stash_prefs_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StashPrefsPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, StashPrefsPayload::backpack,
            ByteBufCodecs.BOOL, StashPrefsPayload::inventoryShulkers,
            StashPrefsPayload::new);

    @Override
    public Type<StashPrefsPayload> type() {
        return TYPE;
    }
}
