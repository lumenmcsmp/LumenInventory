package dev.lumenmc.inventory.stash.net;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** One chest rule on the wire; empty items, icon and name mean "none". */
public record RuleData(List<String> items, String icon, String name) {
    public static final RuleData NONE = new RuleData(List.of(), "", "");
    public static final StreamCodec<RegistryFriendlyByteBuf, RuleData> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(256).apply(ByteBufCodecs.list(64)).cast(), RuleData::items,
            ByteBufCodecs.stringUtf8(256), RuleData::icon,
            ByteBufCodecs.stringUtf8(160), RuleData::name,
            RuleData::new);
}
