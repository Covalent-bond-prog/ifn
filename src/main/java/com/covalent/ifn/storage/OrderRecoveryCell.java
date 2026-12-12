package com.covalent.ifn.storage;

import appeng.api.config.Actionable;
import appeng.api.ids.AEComponents;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.*;
import appeng.api.storage.MEStorage;
import appeng.api.storage.cells.*;
import com.covalent.ifn.registry.IfnItems;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class OrderRecoveryCell implements StorageCell {
    private final ItemStack stack;
    private final ISaveProvider host;

    OrderRecoveryCell(ItemStack stack, @Nullable ISaveProvider host) {
        this.stack = stack;
        this.host = host;
    }

    public static ItemStack pack(AEItemKey item, long count) {
        var stack = new ItemStack(IfnItems.PROGRAM_DATA.get());
        stack.set(DataComponents.MAX_STACK_SIZE, 1);
        stack.set(DataComponents.ITEM_NAME, Component.translatable("item.ifn.order_recovery"));
        stack.set(AEComponents.STORAGE_CELL_INV, List.of(new GenericStack(item, count)));
        return stack;
    }

    static boolean matches(ItemStack stack) {
        return stack.is(IfnItems.PROGRAM_DATA.get()) && stack.has(AEComponents.STORAGE_CELL_INV);
    }

    @Override
    public long extract(AEKey key, long amount, Actionable mode, IActionSource source) {
        MEStorage.checkPreconditions(key, amount, mode, source);
        var contents = stack.getOrDefault(AEComponents.STORAGE_CELL_INV, List.<GenericStack>of());
        if (contents.size() != 1 || !key.equals(contents.getFirst().what())) return 0;
        long stored = contents.getFirst().amount();
        long taken = Math.min(stored, amount);
        if (taken > 0 && mode == Actionable.MODULATE) {
            stack.set(AEComponents.STORAGE_CELL_INV, taken == stored ? List.of()
                    : List.of(new GenericStack(key, stored - taken)));
            if (host != null) host.saveChanges();
        }
        return taken;
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        for (var entry : stack.getOrDefault(AEComponents.STORAGE_CELL_INV, List.<GenericStack>of())) {
            out.add(entry.what(), entry.amount());
        }
    }

    @Override public boolean canFitInsideCell() { return getStatus() == CellState.EMPTY; }
    @Override public Component getDescription() { return stack.getHoverName(); }
    @Override public CellState getStatus() {
        return stack.getOrDefault(AEComponents.STORAGE_CELL_INV, List.<GenericStack>of()).isEmpty() ? CellState.EMPTY : CellState.FULL;
    }
    @Override public double getIdleDrain() { return 0.5; }
    @Override public void persist() {}
}
