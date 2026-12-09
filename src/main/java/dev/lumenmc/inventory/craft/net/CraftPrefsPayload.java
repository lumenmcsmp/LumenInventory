package dev.lumenmc.inventory.craft.net;

import dev.lumenmc.inventory.craft.CraftSettings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: where the player wants crafting to take from. */
public record CraftPrefsPayload(CraftSettings settings) implements CustomPacketPayload {
    public static final Type<CraftPrefsPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "craft_prefs_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CraftPrefsPayload> CODEC = StreamCodec.of(CraftPrefsPayload::write, CraftPrefsPayload::read);

    private static void write(RegistryFriendlyByteBuf b, CraftPrefsPayload p) {
        CraftSettings s = p.settings;
        for (boolean flag : new boolean[] {s.enabled, s.inventoryShulkers, s.backpack, s.backpackShulkers, s.containers}) b.writeBoolean(flag);
        b.writeVarInt(Math.min(s.excludedItems.size(), CraftSettings.MAX_EXCLUDED));
        s.excludedItems.stream().limit(CraftSettings.MAX_EXCLUDED).forEach(e -> b.writeUtf(e, 128));
    }

    private static CraftPrefsPayload read(RegistryFriendlyByteBuf b) {
        CraftSettings s = new CraftSettings();
        s.enabled = b.readBoolean();
        s.inventoryShulkers = b.readBoolean();
        s.backpack = b.readBoolean();
        s.backpackShulkers = b.readBoolean();
        s.containers = b.readBoolean();
        int n = b.readVarInt();
        if (n < 0 || n > CraftSettings.MAX_EXCLUDED) throw new io.netty.handler.codec.DecoderException("list too long: " + n);
        List<String> excluded = new ArrayList<>(n);
        for (int i = 0; i < n; i++) excluded.add(b.readUtf(128));
        s.excludedItems = excluded;
        return new CraftPrefsPayload(s.fix());
    }

    @Override
    public Type<CraftPrefsPayload> type() {
        return TYPE;
    }
}
