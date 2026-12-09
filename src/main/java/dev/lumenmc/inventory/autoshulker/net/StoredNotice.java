package dev.lumenmc.inventory.autoshulker.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** S2C, only to clients that have the mod: "count items went into shulkers" (item = id of the last type). The client decides how to show it. */
public record StoredNotice(int count, String itemId) implements CustomPacketPayload {
    public static final Type<StoredNotice> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "autoshulker_stored_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StoredNotice> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StoredNotice::count,
            ByteBufCodecs.STRING_UTF8, StoredNotice::itemId,
            StoredNotice::new);

    @Override
    public Type<StoredNotice> type() { return TYPE; }
}
