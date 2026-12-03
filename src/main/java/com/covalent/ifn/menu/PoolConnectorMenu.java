package com.covalent.ifn.menu;

import appeng.menu.AEBaseMenu;
import com.covalent.ifn.loom.LoomCompute;
import appeng.menu.SlotSemantics;
import appeng.menu.implementations.MenuTypeBuilder;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.pool.ConnectorSlotInventory;
import com.covalent.ifn.pool.PoolConnectorBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import appeng.menu.guisync.GuiSync;

public class PoolConnectorMenu extends AEBaseMenu {

    public static final MenuType<PoolConnectorMenu> TYPE = MenuTypeBuilder
            .create(PoolConnectorMenu::new, PoolConnectorBlockEntity.class)
            .withMenuTitle(host -> Component.translatable("block.ifn.pool_connector"))
            .buildUnregistered(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "pool_connector"));

    public static final MenuType<PoolConnectorMenu> TYPE_OVERLOAD = MenuTypeBuilder
            .create(PoolConnectorMenu::new, PoolConnectorBlockEntity.class)
            .withMenuTitle(host -> Component.translatable("block.ifn.pool_connector_overload"))
            .buildUnregistered(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "pool_connector_overload"));

    private final PoolConnectorBlockEntity host;

    @GuiSync(10) public long capacity;
    @GuiSync(11) public int members;
    @GuiSync(12) public String state = "sync";
    @GuiSync(13) public String address = "";

    @GuiSync(14) public int quantumState;

    @GuiSync(15) public String binding = "none";
    @GuiSync(16) public long used;

    private long nextNetworkSample;

    public PoolConnectorMenu(MenuType<PoolConnectorMenu> type, int id, Inventory inventory, PoolConnectorBlockEntity host) {
        super(type, id, inventory, host);
        this.host = host;
        addSlot(new PoolQuantumSlot(host.getUpgrades(), 0, host, inventory.player), SlotSemantics.UPGRADE);
        var singularity = new PoolQuantumSlot(new ConnectorSlotInventory(host), 0, host, inventory.player) {
            @Override
            public boolean isActive() {
                return super.isActive() && (!host.quantumCard().isEmpty() || !host.entangledQuantum().isEmpty());
            }
        };
        singularity.setEmptyTooltip(() -> java.util.List.of(appeng.core.definitions.AEItems.QUANTUM_ENTANGLED_SINGULARITY.stack().getHoverName()));
        addSlot(singularity, SlotSemantics.STORAGE_CELL);
        createPlayerInventorySlots(inventory);
    }

    public PoolConnectorBlockEntity getHost() { return host; }

    @Override
    public void broadcastChanges() {
        if (isServerSide() && getPlayer().level().getGameTime() >= nextNetworkSample) {
            nextNetworkSample = getPlayer().level().getGameTime() + 10;
            members = host.admission().devices();
            state = host.statusKey();
            quantumState = host.quantumState().ordinal();
            var pool = host.controller();
            boolean online = host.onlineInPool();
            address = online && pool != null ? pool.addressText() : "";
            var sources = LoomCompute.pooledSources(java.util.List.of(host));
            var meter = LoomCompute.meter(getPlayer().getServer(), sources);
            capacity = meter.capacity();
            used = meter.used();
            binding = host.quantumPaired() ? "quantum" : host.controllerPos() != null ? "wired" : "none";
        }
        super.broadcastChanges();
    }
}
