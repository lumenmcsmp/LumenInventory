package dev.lumenmc.inventory.shulkerpick.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** C2S: "put this item in that hotbar slot", sent by the Litematica Easy Place / Pick Block hook when no loose copy is left. */
public record ShulkerPickPayload(int hotbarSlot, ItemStack stack) implements CustomPacketPayload {
    public static final Type<ShulkerPickPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "shulker_pick_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShulkerPickPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ShulkerPickPayload::hotbarSlot,
            ItemStack.STREAM_CODEC, ShulkerPickPayload::stack,
            ShulkerPickPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
