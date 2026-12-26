package com.covalent.ifn.menu;

import appeng.menu.AEBaseMenu;
import appeng.menu.SlotSemantics;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.slot.AppEngSlot;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.block.MemorySlotBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

public class MemorySlotMenu extends AEBaseMenu {

    public static final MenuType<MemorySlotMenu> TYPE = MenuTypeBuilder
            .create(MemorySlotMenu::new, MemorySlotBlockEntity.class)
            .withMenuTitle(host -> Component.translatable("block.ifn.memory_slot"))
            .buildUnregistered(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "memory_slot"));

    private final MemorySlotBlockEntity host;

    public MemorySlotMenu(MenuType<MemorySlotMenu> type, int id, Inventory playerInventory,
                          MemorySlotBlockEntity host) {
        super(type, id, playerInventory, host);
        this.host = host;
        for (int slot = 0; slot < MemorySlotBlockEntity.SLOT_COUNT; slot++) {
            this.addSlot(new AppEngSlot(host.cardInventory(), slot), SlotSemantics.STORAGE_CELL);
        }
        this.createPlayerInventorySlots(playerInventory);
    }

    @appeng.menu.guisync.GuiSync(10) public long usedBytes;

    @Override
    public void broadcastChanges() {
        if (isServerSide() && getPlayer().getServer().getTickCount() % 5 == 0) usedBytes = host.usedBytes();
        super.broadcastChanges();
    }

    public MemorySlotBlockEntity getHost() {
        return this.host;
    }
}
