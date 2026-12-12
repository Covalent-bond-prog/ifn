package com.covalent.ifn.storage;

import appeng.api.storage.cells.ICellHandler;
import appeng.api.storage.cells.ISaveProvider;
import appeng.api.storage.cells.StorageCell;
import com.covalent.ifn.item.FactoryDiskItem;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class FactoryDiskCellHandler implements ICellHandler {

    @Override
    public boolean isCell(ItemStack stack) {
        return stack.getItem() instanceof FactoryDiskItem || OrderRecoveryCell.matches(stack);
    }

    @Override
    public @Nullable StorageCell getCellInventory(ItemStack stack, @Nullable ISaveProvider host) {
        if (OrderRecoveryCell.matches(stack)) return new OrderRecoveryCell(stack, host);
        if (!isCell(stack)) {
            return null;
        }
        return new FactoryDiskCell(stack, host);
    }
}
