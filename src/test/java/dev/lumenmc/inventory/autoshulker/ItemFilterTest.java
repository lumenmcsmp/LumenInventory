package dev.lumenmc.inventory.autoshulker;

import dev.lumenmc.inventory.autoshulker.logic.ItemFilter;
import dev.lumenmc.inventory.autoshulker.net.PrefsPayload;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ItemFilterTest {
    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        DataComponentMap plain = DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build();
        BuiltInRegistries.ITEM.listElements().forEach(h -> {
            if (!h.areComponentsBound()) h.bindComponents(plain);
        });
    }

    private static RegistryFriendlyByteBuf buf() { return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY); }

    @Test
    void offAllowsEverything() {
        ItemFilter f = new ItemFilter(ItemFilter.OFF, List.of("minecraft:stone"));
        assertTrue(f.allows(new ItemStack(Items.STONE)));
        assertTrue(f.allows(new ItemStack(Items.DIRT)));
    }

    @Test
    void allowListOnlyListed() {
        ItemFilter f = new ItemFilter(ItemFilter.ALLOW, List.of("minecraft:stone", "diamond"));
        assertTrue(f.allows(new ItemStack(Items.STONE)));
        assertTrue(f.allows(new ItemStack(Items.DIAMOND)));
        assertFalse(f.allows(new ItemStack(Items.DIRT)));
        assertFalse(new ItemFilter(ItemFilter.ALLOW, List.of()).allows(new ItemStack(Items.STONE)));
    }

    @Test
    void denyListAllButListed() {
        ItemFilter f = new ItemFilter(ItemFilter.DENY, List.of("minecraft:diamond"));
        assertFalse(f.allows(new ItemStack(Items.DIAMOND)));
        assertTrue(f.allows(new ItemStack(Items.DIRT)));
        assertTrue(new ItemFilter(ItemFilter.DENY, List.of()).allows(new ItemStack(Items.DIRT)));
    }

    @Test
    void sanitizeDropsGarbageAndDuplicates() {
        List<String> r = ItemFilter.sanitize(List.of("Stone", "minecraft:stone", "bad id!", "#logs", " ", "x:y"), 10);
        assertEquals(List.of("minecraft:stone", "#minecraft:logs", "x:y"), r);
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 500; i++) many.add("m:i" + i);
        assertEquals(ItemFilter.MAX_ENTRIES, new ItemFilter(ItemFilter.ALLOW, many).entries().size());
        assertEquals(5, new ItemFilter(ItemFilter.ALLOW, many).limited(5).entries().size());
    }

    @Test
    void tagEntriesParse() {
        ItemFilter f = new ItemFilter(ItemFilter.ALLOW, List.of("#minecraft:logs"));
        assertEquals(List.of("#minecraft:logs"), f.entries());
    }

    @Test
    void codecRoundTrip() {
        PrefsPayload p = new PrefsPayload(true, false, true, 5L, true, new ItemFilter(ItemFilter.DENY, List.of("minecraft:dirt", "#minecraft:logs")));
        RegistryFriendlyByteBuf b = buf();
        PrefsPayload.CODEC.encode(b, p);
        assertEquals(p, PrefsPayload.CODEC.decode(b));
        assertFalse(b.isReadable());
    }

    @Test
    void oldClientPayloadMeansOldBehaviour() {
        RegistryFriendlyByteBuf b = buf();
        b.writeBoolean(true);
        b.writeBoolean(true);
        b.writeBoolean(false);
        b.writeVarLong(3L);
        PrefsPayload p = PrefsPayload.CODEC.decode(b);
        assertFalse(p.always());
        assertEquals(ItemFilter.OFF, p.filter().mode());
        assertEquals(3L, p.lockMask());
    }

    @Test
    void hostileLengthIsRejectedAndLongListsCut() {
        RegistryFriendlyByteBuf b = buf();
        b.writeBoolean(true); b.writeBoolean(true); b.writeBoolean(true); b.writeVarLong(0);
        b.writeBoolean(true); b.writeVarInt(1); b.writeVarInt(5_000_000);
        assertThrows(RuntimeException.class, () -> PrefsPayload.CODEC.decode(b));
        RegistryFriendlyByteBuf c = buf();
        c.writeBoolean(true); c.writeBoolean(true); c.writeBoolean(true); c.writeVarLong(0);
        c.writeBoolean(true); c.writeVarInt(1); c.writeVarInt(900);
        for (int i = 0; i < 900; i++) c.writeUtf("m:i" + i);
        assertEquals(ItemFilter.MAX_ENTRIES, PrefsPayload.CODEC.decode(c).filter().entries().size());
    }

    @Test
    void entriesLongerThanTheWireLimitAreDropped() {
        String longId = "minecraft:" + "a".repeat(200);
        assertNull(ItemFilter.canonical(longId));
        assertNull(ItemFilter.canonical("#" + longId));
        ItemFilter f = new ItemFilter(ItemFilter.ALLOW, List.of(longId, "minecraft:stone"));
        assertEquals(List.of("minecraft:stone"), f.entries());
        // what the client would send always encodes
        RegistryFriendlyByteBuf b = buf();
        PrefsPayload.CODEC.encode(b, new PrefsPayload(true, true, false, 0L, false, f));
        assertEquals(f, PrefsPayload.CODEC.decode(b).filter());
    }
}
