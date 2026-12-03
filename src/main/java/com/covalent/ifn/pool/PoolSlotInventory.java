package com.covalent.ifn.pool;

import appeng.api.inventories.InternalInventory;
import com.covalent.ifn.pool.PoolControllerBlockEntity.SlotMode;
import net.minecraft.world.item.ItemStack;

public class PoolSlotInventory implements InternalInventory {

    private final PoolControllerBlockEntity host;
    private final boolean quantum;

    public PoolSlotInventory(PoolControllerBlockEntity host, boolean quantum) {
        this.host = host;
        this.quantum = quantum;
    }

    @Override
    public int size() {
        return PoolControllerBlockEntity.SLOT_COUNT;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        if (quantum) return host.getQuantumSingularity(slot);
        return host.getLinkCard(slot);
    }

    @Override
    public void setItemDirect(int slot, ItemStack stack) {
        if (quantum) host.setSingularity(slot, stack);
        else host.setLink(slot, stack);
    }

    @Override
    public int getSlotLimit(int slot) {
        return 1;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        if (quantum) return host.slotMode(slot) == SlotMode.QUANTUM
                && stack.is(appeng.core.definitions.AEItems.QUANTUM_ENTANGLED_SINGULARITY.asItem());
        return host.acceptsLink(slot, stack);
    }
}
