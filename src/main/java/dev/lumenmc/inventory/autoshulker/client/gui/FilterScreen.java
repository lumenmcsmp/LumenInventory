package dev.lumenmc.inventory.autoshulker.client.gui;

import dev.lumenmc.inventory.autoshulker.client.ClientConfig;
import dev.lumenmc.inventory.autoshulker.logic.ItemFilter;
import dev.lumenmc.ui.dialog.ItemPicker;
import dev.lumenmc.ui.dialog.TextPrompt;
import dev.lumenmc.ui.screen.ListScreen;
import dev.lumenmc.ui.widget.ListView;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/** The item filter list: items and tags, added from a picker, the hand or by typing a tag; each row has a remove button. */
final class FilterScreen {
    private FilterScreen() {}

    static Screen create(Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        List<String> data = ClientConfig.get().filterEntries;
        Runnable reopen = () -> mc.execute(() -> mc.setScreenAndShow(create(parent)));
        Screen[] self = new Screen[1];
        ListScreen.Builder<String> b = ListScreen.<String>builder(Component.translatable("lumenautoshulker.filter.title"),
                        () -> List.copyOf(data), s -> s, s -> s)
                .title(s -> label(s))
                .subtitle(s -> Component.literal(s))
                .icon(s -> s.startsWith("#") ? ItemStack.EMPTY : stackOf(s))
                .emptyText(Component.translatable("lumenautoshulker.filter.empty"))
                .action(ListView.RowAction.<String>of("✕", 22, s -> {
                    data.remove(s);
                    ClientConfig.save();
                    reopen.run();
                }));
        b.extra(Component.translatable("lumenautoshulker.filter.add_item"), () -> mc.setScreenAndShow(new ItemPicker(self[0],
                item -> !(item instanceof BlockItem bi && bi.getBlock() instanceof ShulkerBoxBlock),
                id -> add(data, id, reopen))));
        b.extra(Component.translatable("lumenautoshulker.filter.add_hand"), () -> {
            ItemStack hand = mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandItem();
            if (hand.isEmpty()) {
                if (mc.player != null) mc.player.sendOverlayMessage(Component.translatable("lumenautoshulker.filter.hand_empty"));
                return;
            }
            add(data, BuiltInRegistries.ITEM.getKey(hand.getItem()).toString(), reopen);
        });
        b.extra(Component.translatable("lumenautoshulker.filter.add_tag"), () -> TextPrompt.open(self[0],
                Component.translatable("lumenautoshulker.filter.tag_prompt").getString(), "#minecraft:",
                v -> add(data, v.startsWith("#") ? v : "#" + v, reopen)));
        self[0] = b.build(parent);
        return self[0];
    }

    private static Component label(String s) {
        if (s.startsWith("#")) return Component.translatable("lumenautoshulker.filter.tag", s.substring(1));
        ItemStack stack = stackOf(s);
        if (!stack.isEmpty()) return stack.getHoverName();
        Item item = itemOf(s);
        return item == null ? Component.literal(s) : Component.translatable(item.getDescriptionId());
    }

    private static Item itemOf(String id) {
        Identifier i = Identifier.tryParse(id);
        return i == null ? null : BuiltInRegistries.ITEM.getOptional(i).orElse(null);
    }

    /** EMPTY (a text only row) on the title screen: item components are bound when a world loads, new ItemStack would crash. */
    private static ItemStack stackOf(String id) {
        Item item = itemOf(id);
        return item == null || !item.builtInRegistryHolder().areComponentsBound() ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static void add(List<String> data, String raw, Runnable reopen) {
        String c = ItemFilter.canonical(raw);
        Minecraft mc = Minecraft.getInstance();
        if (c == null || data.contains(c)) return;
        if (data.size() >= ItemFilter.MAX_ENTRIES) {
            if (mc.player != null) mc.player.sendOverlayMessage(Component.translatable("lumenautoshulker.filter.full", ItemFilter.MAX_ENTRIES));
            return;
        }
        data.add(c);
        ClientConfig.save();
        reopen.run();
    }
}
