package com.covalent.ifn;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class Wrench {

    public static final TagKey<Item> TAG =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/wrench"));

    public static boolean is(ItemStack stack) {
        return !stack.isEmpty() && stack.is(TAG);
    }

    private Wrench() {
    }
}
