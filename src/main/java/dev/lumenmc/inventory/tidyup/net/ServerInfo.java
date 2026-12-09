package dev.lumenmc.inventory.tidyup.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** S2C on join: tells a client with the mod that the server can do the work (fast path) and its limits. */
public record ServerInfo(boolean enabled, int cooldownTicks) implements CustomPacketPayload {
    public static final Type<ServerInfo> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "tidyup_info_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerInfo> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ServerInfo::enabled,
            ByteBufCodecs.VAR_INT, ServerInfo::cooldownTicks,
            ServerInfo::new);

    @Override
    public Type<ServerInfo> type() { return TYPE; }
}
