package com.covalent.ifn.block;

import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.inventories.ISegmentedInventory;
import appeng.api.inventories.InternalInventory;
import appeng.api.storage.ILinkStatus;
import appeng.api.storage.IPatternAccessTermMenuHost;
import appeng.api.storage.IStorageMounts;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.ISubMenuHost;
import appeng.api.storage.ITerminalHost;
import appeng.api.storage.MEStorage;
import appeng.api.util.IConfigManager;
import appeng.api.util.IConfigurableObject;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import appeng.helpers.IPatternTerminalLogicHost;
import appeng.helpers.IPatternTerminalMenuHost;
import appeng.menu.ISubMenu;
import appeng.parts.encoding.PatternEncodingLogic;
import appeng.parts.reporting.CraftingTerminalPart;
import com.covalent.ifn.factory.FactoryBus;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public class FactoryRouterBlockEntity extends AENetworkedBlockEntity
        implements ITerminalHost, IConfigurableObject, ISubMenuHost,
        ISegmentedInventory, IPatternTerminalMenuHost, IPatternTerminalLogicHost,
        IPatternAccessTermMenuHost, IStorageProvider {

    private final appeng.util.inv.AppEngInternalInventory craftingGrid =
            new appeng.util.inv.AppEngInternalInventory(9);
    private PatternEncodingLogic encodingLogic;
    private final java.util.Map<Player,net.minecraft.world.inventory.MenuType<?>> terminalModes=new java.util.WeakHashMap<>();
    public void rememberTerminal(Player player,net.minecraft.world.inventory.MenuType<?> type) {
        if(!player.level().isClientSide) terminalModes.put(player,type);
    }
    private final com.covalent.ifn.display.DisplayAdapter display = new com.covalent.ifn.display.DisplayAdapter();
    public com.covalent.ifn.display.DisplayAdapter display() { return display; }
    private final com.covalent.ifn.loom.LoomProvider loom=new com.covalent.ifn.loom.LoomProvider(this);
    public com.covalent.ifn.loom.LoomProvider loom() { return loom; }
    private final com.covalent.ifn.loom.LoomServices services = new com.covalent.ifn.loom.LoomServices(this);
    public com.covalent.ifn.loom.LoomServices services() { return services; }
    private final com.covalent.ifn.loom.k0.FactoryKernel kernel = new com.covalent.ifn.loom.k0.FactoryKernel(this);
    public com.covalent.ifn.loom.k0.FactoryKernel kernel() { return kernel; }
    private final com.covalent.ifn.loom.LoomHardware hardware = new com.covalent.ifn.loom.LoomHardware();
    public com.covalent.ifn.loom.LoomHardware hardware() { return hardware; }
    private final com.covalent.ifn.loom.ScriptNetworkConfig scriptNetwork=new com.covalent.ifn.loom.ScriptNetworkConfig();
    public com.covalent.ifn.loom.ScriptNetworkConfig scriptNetwork(){return scriptNetwork;}

    @Override
    public void saveAdditional(net.minecraft.nbt.CompoundTag tag,net.minecraft.core.HolderLookup.Provider registry) {
        super.saveAdditional(tag,registry);
        tag.put("loom",loom.save(registry));
        tag.put("workshops",loom.workshops().save(registry));
        tag.put("loomServices",services.save());
        tag.put("scriptNetwork",scriptNetwork.save());
        var settings=new net.minecraft.nbt.CompoundTag();
        config.writeToNBT(settings,registry);tag.put("terminalSettings",settings);
    }
    @Override
    public void loadTag(net.minecraft.nbt.CompoundTag tag,net.minecraft.core.HolderLookup.Provider registry) {
        super.loadTag(tag,registry);
        loom.load(tag.getCompound("loom"),registry);
        loom.workshops().load(tag.getCompound("workshops"),registry);
        services.load(tag.getCompound("loomServices"));
        scriptNetwork.load(tag.getCompound("scriptNetwork"));
        config.readFromNBT(tag.getCompound("terminalSettings"),registry);
    }
    @Override
    public void onChunkUnloaded() { kernel.shutdown(); hardware.clear(); loom.detach(); super.onChunkUnloaded(); }
    @Override
    public void setRemoved() { kernel.shutdown(); hardware.clear(); loom.detach(); super.setRemoved(); }
    @Override
    public void addAdditionalDrops(Level world,BlockPos pos,java.util.List<ItemStack> drops) {
        super.addAdditionalDrops(world,pos,drops); loom.drops(drops); loom.workshops().drops(drops);
    }
    @Override
    public void clearContent() { super.clearContent(); loom.clear(); loom.workshops().clear(); }


    private final IConfigManager config = IConfigManager.builder(this::saveChanges)
            .registerSetting(appeng.api.config.Settings.SORT_BY, appeng.api.config.SortOrder.NAME)
            .registerSetting(appeng.api.config.Settings.VIEW_MODE, appeng.api.config.ViewItems.ALL)
            .registerSetting(appeng.api.config.Settings.SORT_DIRECTION, appeng.api.config.SortDir.ASCENDING)
            .registerSetting(appeng.api.config.Settings.TERMINAL_SHOW_PATTERN_PROVIDERS, appeng.api.config.ShowPatternProviders.VISIBLE)
            .build();

    private static final MEStorage EMPTY = new MEStorage() {
        @Override
        public Component getDescription() {
            return Component.translatable("ifn.cell.factory_disk");
        }
    };

    public FactoryRouterBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.FACTORY_ROUTER.get(), pos, state);
        this.getMainNode()
                .setFlags(GridFlags.REQUIRE_CHANNEL)
                .setIdlePowerUsage(1.0)
                .addService(appeng.api.networking.crafting.ICraftingProvider.class,loom)
                .addService(IStorageProvider.class, this);
    }

    @Override
    public MEStorage getInventory() {
        IGridNode node = this.getMainNode().getNode();
        if (node == null || node.getGrid() == null || this.getLevel() == null) {
            return EMPTY;
        }
        FactoryBus bus = FactoryBus.of(this.getLevel(), this.getBlockPos());
        return bus == null ? EMPTY : bus.storage(this.getLevel());
    }

    @Override
    public void mountInventories(IStorageMounts storageMounts) {
        if (!this.getMainNode().isOnline() || this.getLevel() == null) {
            return;
        }
        FactoryBus bus = FactoryBus.of(this.getLevel(), this.getBlockPos());
        if (bus != null) {
            storageMounts.mount(bus.storage(this.getLevel()), 0);
        }
    }

    @Override
    public ILinkStatus getLinkStatus() {
        return ILinkStatus.ofManagedNode(this.getMainNode());
    }

    @Override
    public IConfigManager getConfigManager() {
        return this.config;
    }

    @Override
    public InternalInventory getSubInventory(ResourceLocation id) {
        if (id.equals(CraftingTerminalPart.INV_CRAFTING)) {
            return this.craftingGrid;
        }
        if (id.equals(ISegmentedInventory.UPGRADES)) {
            return this.getUpgrades();
        }
        return null;
    }

    @Override
    public PatternEncodingLogic getLogic() {
        if (this.encodingLogic == null) {
            this.encodingLogic = new PatternEncodingLogic(this);
        }
        return this.encodingLogic;
    }

    @Override
    public void markForSave() {
        this.saveChanges();
    }

    @Override
    public IGridNode getGridNode() {
        return this.getMainNode().getNode();
    }

    @Override
    public Level getLevel() {
        return super.getLevel();
    }

    @Override
    public void returnToMainMenu(Player player, ISubMenu subMenu) {
        var type=terminalModes.getOrDefault(player,com.covalent.ifn.menu.FactoryStorageMenu.TYPE);
        appeng.menu.MenuOpener.open(type,player,subMenu.getLocator(),true);
    }

    @Override
    public ItemStack getMainMenuIcon() {
        return new ItemStack(this.getBlockState().getBlock());
    }
}
