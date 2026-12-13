package dev.real.gear;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.component.ItemContainerContents;

record PackContents(ItemContainerContents items) {
    static final PackContents EMPTY = new PackContents(ItemContainerContents.EMPTY);
    static final Codec<PackContents> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(1,1).optionalFieldOf("data_version",1).forGetter(value -> 1),
            ItemContainerContents.CODEC.fieldOf("items").forGetter(PackContents::items)
    ).apply(instance,(version,items) -> new PackContents(items)));
}
