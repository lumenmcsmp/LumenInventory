package dev.lumenmc.inventory.stash.net;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** S2C: icons and names of assigned chests (global and the player's own), for the chest search. */
public record AssignLabels(List<Label> labels) implements CustomPacketPayload {
    public static final int MAX = 2048;

    public record Label(String dim, BlockPos pos, String icon, String name) {
        static final StreamCodec<RegistryFriendlyByteBuf, Label> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(256), Label::dim,
                BlockPos.STREAM_CODEC, Label::pos,
                ByteBufCodecs.stringUtf8(256), Label::icon,
                ByteBufCodecs.stringUtf8(160), Label::name,
                Label::new);
    }

    public static final Type<AssignLabels> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "assign_labels_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AssignLabels> CODEC = StreamCodec.composite(
            Label.CODEC.apply(ByteBufCodecs.list(MAX)), AssignLabels::labels,
            AssignLabels::new);

    @Override
    public Type<AssignLabels> type() {
        return TYPE;
    }
}
