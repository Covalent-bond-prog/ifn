package com.covalent.ifn.pool;

import appeng.api.inventories.InternalInventory;
import appeng.core.definitions.AEItems;
import net.minecraft.world.item.ItemStack;

public class ConnectorSlotInventory implements InternalInventory {
    private final PoolConnectorBlockEntity host;

    public ConnectorSlotInventory(PoolConnectorBlockEntity host) {
        this.host = host;
    }

    @Override
    public int size() { return 1; }

    @Override
    public int getSlotLimit(int slot) { return 1; }

    @Override
    public ItemStack getStackInSlot(int slot) { return host.entangledQuantum(); }

    @Override
    public void setItemDirect(int slot, ItemStack stack) { host.setEntangledQuantum(stack); }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return !host.quantumCard().isEmpty() && stack.is(AEItems.QUANTUM_ENTANGLED_SINGULARITY.asItem());
    }
}
