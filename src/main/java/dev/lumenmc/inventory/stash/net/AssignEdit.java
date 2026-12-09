package dev.lumenmc.inventory.stash.net;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: one change to a chest's rules. {@code op} is the ordinal of {@code Assignments.Op}; the server checks everything. */
public record AssignEdit(BlockPos pos, boolean global, int op, String value) implements CustomPacketPayload {
    public static final Type<AssignEdit> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "assign_edit_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AssignEdit> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, AssignEdit::pos,
            ByteBufCodecs.BOOL, AssignEdit::global,
            ByteBufCodecs.VAR_INT, AssignEdit::op,
            ByteBufCodecs.stringUtf8(256), AssignEdit::value,
            AssignEdit::new);

    @Override
    public Type<AssignEdit> type() {
        return TYPE;
    }
}
