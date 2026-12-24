package com.covalent.ifn.builder;

import com.covalent.ifn.registry.IfnBlocks;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class BuilderStock {
    private static final int CAPACITY = 16384;
    private final Map<Item, Integer> counts = new HashMap<>();
    private int used;

    int count(Item item) { return counts.getOrDefault(item, 0); }
    private int room(Item item) {
        int limit = item == IfnBlocks.FACTORY_FLOOR.get().asItem() || item == IfnBlocks.WORKSHOP_FLOOR.get().asItem()
                ? 4096 : 8192;
        return Math.min(CAPACITY - used, limit - count(item));
    }

    ItemStack insert(ItemStack stack, boolean simulate) {
        if (stack.isEmpty() || !stack.getComponentsPatch().isEmpty() || !WorkshopPlan.accepts(stack.getItem())) return stack;
        Item item = stack.getItem();
        int n = Math.min(stack.getCount(), room(item));
        if (n <= 0) return stack;
        if (!simulate) {
            counts.merge(item, n, Integer::sum);
            used += n;
        }
        return stack.copyWithCount(stack.getCount() - n);
    }

    ItemStack extract(Item item, int amount, boolean simulate) {
        int current = count(item), n = Math.min(current, amount);
        if (n <= 0) return ItemStack.EMPTY;
        if (!simulate) {
            if (n == current) counts.remove(item);
            else counts.put(item, current - n);
            used -= n;
        }
        return new ItemStack(item, n);
    }

    void drops(List<ItemStack> drops) {
        counts.forEach((item, n) -> {
            int size = item.getDefaultMaxStackSize();
            for (int i = n; i > 0; i -= size) drops.add(new ItemStack(item, Math.min(i, size)));
        });
    }

    void clear() {
        counts.clear();
        used = 0;
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        counts.forEach((item, n) -> tag.putInt(BuiltInRegistries.ITEM.getKey(item).toString(), n));
        return tag;
    }

    void load(CompoundTag tag) {
        clear();
        for (var key : tag.getAllKeys()) {
            var id = ResourceLocation.tryParse(key);
            if (id == null) continue;
            var item = BuiltInRegistries.ITEM.get(id);
            if (item != null && tag.getInt(key) > 0) insert(new ItemStack(item, tag.getInt(key)), false);
        }
    }
}
