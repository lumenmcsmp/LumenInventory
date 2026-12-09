package dev.lumenmc.inventory.stash.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** S2C, sent once on join to clients that have the mod: the server's limits, shown in the panel and tooltips. */
public record StashInfo(int range, int maxRange, int cooldownTicks, boolean stackHotbar) implements CustomPacketPayload {
    public static final Type<StashInfo> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "stash_info_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StashInfo> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StashInfo::range,
            ByteBufCodecs.VAR_INT, StashInfo::maxRange,
            ByteBufCodecs.VAR_INT, StashInfo::cooldownTicks,
            ByteBufCodecs.BOOL, StashInfo::stackHotbar,
            StashInfo::new);

    @Override
    public Type<StashInfo> type() {
        return TYPE;
    }
}
