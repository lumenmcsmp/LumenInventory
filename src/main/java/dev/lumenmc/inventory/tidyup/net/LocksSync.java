package dev.lumenmc.inventory.tidyup.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: the client's current slot locks (same bit layout as {@link OpRequest#lockedMask()}), so the server's automatic refill respects them. */
public record LocksSync(long mask) implements CustomPacketPayload {
    public static final Type<LocksSync> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "tidyup_locks_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LocksSync> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, LocksSync::mask, LocksSync::new);

    @Override
    public Type<LocksSync> type() { return TYPE; }
}
