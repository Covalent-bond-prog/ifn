package com.covalent.ifn.menu;

import appeng.api.inventories.InternalInventory;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import appeng.menu.slot.AppEngSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

class PoolQuantumSlot extends AppEngSlot {
    private final AENetworkedBlockEntity host;
    private final Player viewer;

    PoolQuantumSlot(InternalInventory inventory, int index, AENetworkedBlockEntity host, Player viewer) {
        super(inventory, index);
        this.host = host;
        this.viewer = viewer;
    }

    protected boolean protectedItem(ItemStack stack) {
        return true;
    }

    private boolean canEdit(Player player) {
        if (player.level().isClientSide()) return true;
        var node = host.getMainNode().getNode();
        return node != null && (node.getOwningPlayerId() < 0 || player.getUUID().equals(node.getOwningPlayerProfileId()));
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return (canEdit(viewer) || !protectedItem(stack) && !protectedItem(getItem())) && super.mayPlace(stack);
    }

    @Override
    public boolean mayPickup(Player player) {
        return (canEdit(player) || !protectedItem(getItem())) && super.mayPickup(player);
    }
}
