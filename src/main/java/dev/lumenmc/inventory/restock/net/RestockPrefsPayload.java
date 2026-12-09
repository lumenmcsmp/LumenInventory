package dev.lumenmc.inventory.restock.net;

import dev.lumenmc.inventory.restock.RestockSettings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: the player's own AutoRestock choices, sent on join and when they change. The server still applies its limits. */
public record RestockPrefsPayload(RestockSettings settings) implements CustomPacketPayload {
    public static final Type<RestockPrefsPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "restock_prefs_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RestockPrefsPayload> CODEC = StreamCodec.of(RestockPrefsPayload::write, RestockPrefsPayload::read);

    private static void write(RegistryFriendlyByteBuf b, RestockPrefsPayload p) {
        RestockSettings s = p.settings;
        for (boolean flag : new boolean[] {s.enabled, s.offhand, s.tools, s.food, s.blocks, s.potions, s.other}) b.writeBoolean(flag);
        b.writeVarInt(s.threshold);
        writeList(b, s.sources);
        writeList(b, s.excludedItems);
    }

    private static RestockPrefsPayload read(RegistryFriendlyByteBuf b) {
        RestockSettings s = new RestockSettings();
        s.enabled = b.readBoolean();
        s.offhand = b.readBoolean();
        s.tools = b.readBoolean();
        s.food = b.readBoolean();
        s.blocks = b.readBoolean();
        s.potions = b.readBoolean();
        s.other = b.readBoolean();
        s.threshold = b.readVarInt();
        s.sources = readList(b);
        s.excludedItems = readList(b);
        return new RestockPrefsPayload(s.fix());
    }

    private static void writeList(RegistryFriendlyByteBuf b, List<String> list) {
        int n = Math.min(list.size(), RestockSettings.MAX_EXCLUDED);
        b.writeVarInt(n);
        for (int i = 0; i < n; i++) b.writeUtf(list.get(i), 128);
    }

    private static List<String> readList(RegistryFriendlyByteBuf b) {
        int n = b.readVarInt();
        if (n < 0 || n > RestockSettings.MAX_EXCLUDED) throw new io.netty.handler.codec.DecoderException("list too long: " + n);
        List<String> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add(b.readUtf(128));
        return out;
    }

    @Override
    public Type<RestockPrefsPayload> type() {
        return TYPE;
    }
}
