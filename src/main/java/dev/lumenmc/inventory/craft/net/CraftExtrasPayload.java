package dev.lumenmc.inventory.craft.net;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

/** S2C: how many of each item the open crafting window could take from outside the inventory. */
public record CraftExtrasPayload(int containerId, Map<Item, Integer> items) implements CustomPacketPayload {
    public static final Type<CraftExtrasPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumeninventory", "craft_extras_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CraftExtrasPayload> CODEC = StreamCodec.of(CraftExtrasPayload::write, CraftExtrasPayload::read);
    private static final int MAX = 4096;

    private static void write(RegistryFriendlyByteBuf b, CraftExtrasPayload p) {
        b.writeVarInt(p.containerId);
        b.writeVarInt(Math.min(p.items.size(), MAX));
        p.items.entrySet().stream().limit(MAX).forEach(e -> {
            b.writeVarInt(BuiltInRegistries.ITEM.getId(e.getKey()));
            b.writeVarInt(e.getValue());
        });
    }

    private static CraftExtrasPayload read(RegistryFriendlyByteBuf b) {
        int containerId = b.readVarInt();
        int n = b.readVarInt();
        if (n < 0 || n > MAX) throw new io.netty.handler.codec.DecoderException("too many items: " + n);
        Map<Item, Integer> items = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) items.put(BuiltInRegistries.ITEM.byId(b.readVarInt()), b.readVarInt());
        return new CraftExtrasPayload(containerId, items);
    }

    @Override
    public Type<CraftExtrasPayload> type() {
        return TYPE;
    }
}
