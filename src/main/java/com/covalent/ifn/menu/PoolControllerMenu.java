package com.covalent.ifn.menu;

import appeng.menu.AEBaseMenu;
import com.covalent.ifn.loom.LoomCompute;
import appeng.menu.SlotSemantics;
import appeng.menu.implementations.MenuTypeBuilder;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.pool.PoolControllerBlockEntity;
import com.covalent.ifn.pool.PoolSlotInventory;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import appeng.menu.guisync.GuiSync;

public class PoolControllerMenu extends AEBaseMenu {

    public static final MenuType<PoolControllerMenu> TYPE = MenuTypeBuilder
            .create(PoolControllerMenu::new, PoolControllerBlockEntity.class)
            .withMenuTitle(host -> Component.translatable("block.ifn.pool_controller"))
            .buildUnregistered(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "pool_controller"));

    private final PoolControllerBlockEntity host;

    @GuiSync(10) public long capacity;
    @GuiSync(11) public int members;
    @GuiSync(12) public String state = "sync";
    @GuiSync(13) public String address = "";

    @GuiSync(14) public int quantumStates;

    @GuiSync(15) public int bound;
    @GuiSync(16) public long used;
    @GuiSync(17) public long ethernetGroups;
    private long nextNetworkSample;

    public PoolControllerMenu(MenuType<PoolControllerMenu> type, int id, Inventory inventory, PoolControllerBlockEntity host) {
        super(type, id, inventory, host);
        this.host = host;
        var links = new PoolSlotInventory(host, false);
        var quanta = new PoolSlotInventory(host, true);
        for (int i = 0; i < links.size(); i++) {
            final int linkIndex = i;
            var linkSlot = new PoolQuantumSlot(links, i, host, inventory.player) {
                @Override
                protected boolean protectedItem(net.minecraft.world.item.ItemStack stack) {
                    return PoolControllerBlockEntity.detectModePublic(stack) == PoolControllerBlockEntity.SlotMode.QUANTUM
                            || !host.getQuantumSingularity(linkIndex).isEmpty();
                }
            };
            linkSlot.setEmptyTooltip(() -> java.util.List.of(Component.translatable("gui.ifn.pool.link_hint")));
            addSlot(linkSlot, SlotSemantics.UPGRADE);
        }
        for (int i = 0; i < quanta.size(); i++) {
            final int linkIndex = i;
            addSlot(new PoolQuantumSlot(quanta, i, host, inventory.player) {
                @Override
                public boolean isActive() {
                    return super.isActive() && (host.slotMode(linkIndex) == PoolControllerBlockEntity.SlotMode.QUANTUM
                            || !host.getQuantumSingularity(linkIndex).isEmpty());
                }
            }, SlotSemantics.MACHINE_INPUT);
        }
        createPlayerInventorySlots(inventory);
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide()) {
            quantumStates = 0;
            for (int i = 0; i < PoolControllerBlockEntity.SLOT_COUNT; i++)
                quantumStates |= host.quantumState(i).ordinal() << (3 * i);
            long now = getPlayer().level().getGameTime();
            if (now >= nextNetworkSample) {
                nextNetworkSample = now + 10;
                ethernetGroups = host.ethernetGroups();
                bound = host.boundConnectorCount();
                members = host.connectedCount();
                var sources = LoomCompute.pooledSources(host.loadedConnectors());
                var meter = LoomCompute.meter(getPlayer().getServer(), sources);
                capacity = meter.capacity();
                used = meter.used();
            }
            state = host.statusKey();
            address = host.addressText();
        }
        super.broadcastChanges();
    }
}
