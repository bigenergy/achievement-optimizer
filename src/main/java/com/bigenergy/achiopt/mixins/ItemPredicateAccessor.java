package com.bigenergy.achiopt.mixins;

import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;

@Mixin(ItemPredicate.class)
public interface ItemPredicateAccessor {

    @Accessor("items")
    Set<Item> achiopt$getItems();

    @Accessor("tag")
    TagKey<Item> achiopt$getTag();
}
