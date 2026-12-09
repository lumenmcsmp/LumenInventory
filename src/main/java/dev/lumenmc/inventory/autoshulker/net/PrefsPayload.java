package dev.lumenmc.inventory.autoshulker.net;

import dev.lumenmc.inventory.autoshulker.logic.ItemFilter;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S, sent on join and whenever something changes: the player's own switches, TidyUp's slot-lock mask
 * (bit i = inventory slot i), and since 0.3.0 the store mode ({@code always}: also when the inventory is not full)
 * and the item filter. Old clients stop after the lock mask; the decoder then uses the old behaviour.
 */
public record PrefsPayload(boolean autoPickup, boolean shiftClick, boolean skipLockedBoxes, long lockMask,
                           boolean always, ItemFilter filter) implements CustomPacketPayload {
    public static final Type<PrefsPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "autoshulker_prefs_v1"));
    /** Anything above this is a broken or hostile client and is rejected outright; the server's own limit is applied later. */
    static final int HARD_MAX = 1000;
    static final int MAX_ID_LENGTH = ItemFilter.MAX_ID_LENGTH;

    public static final StreamCodec<RegistryFriendlyByteBuf, PrefsPayload> CODEC = StreamCodec.of(PrefsPayload::write, PrefsPayload::read);

    /** Pre-0.3.0 shape: only when full, no filter. */
    public PrefsPayload(boolean autoPickup, boolean shiftClick, boolean skipLockedBoxes, long lockMask) {
        this(autoPickup, shiftClick, skipLockedBoxes, lockMask, false, ItemFilter.NONE);
    }

    private static void write(RegistryFriendlyByteBuf b, PrefsPayload p) {
        b.writeBoolean(p.autoPickup);
        b.writeBoolean(p.shiftClick);
        b.writeBoolean(p.skipLockedBoxes);
        b.writeVarLong(p.lockMask);
        b.writeBoolean(p.always);
        b.writeVarInt(p.filter.mode());
        List<String> e = p.filter.entries();
        b.writeVarInt(e.size());
        for (String s : e) b.writeUtf(s, MAX_ID_LENGTH);
    }

    private static PrefsPayload read(RegistryFriendlyByteBuf b) {
        boolean pickup = b.readBoolean(), shift = b.readBoolean(), skip = b.readBoolean();
        long mask = b.readVarLong();
        if (!b.isReadable()) return new PrefsPayload(pickup, shift, skip, mask);
        boolean always = b.readBoolean();
        int mode = b.readVarInt();
        int n = b.readVarInt();
        if (n < 0 || n > HARD_MAX) throw new io.netty.handler.codec.DecoderException("filter too long: " + n);
        List<String> entries = new ArrayList<>(Math.min(n, ItemFilter.MAX_ENTRIES));
        for (int i = 0; i < n; i++) {
            String s = b.readUtf(MAX_ID_LENGTH);
            if (entries.size() < ItemFilter.MAX_ENTRIES) entries.add(s);
        }
        return new PrefsPayload(pickup, shift, skip, mask, always, new ItemFilter(mode, entries));
    }

    @Override
    public Type<PrefsPayload> type() { return TYPE; }
}
