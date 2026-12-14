package com.covalent.ifn.pool;

import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IManagedGridNode;
import appeng.api.orientation.BlockOrientation;
import appeng.api.orientation.RelativeSide;
import appeng.me.energy.IEnergyOverlayGridConnection;
import appeng.me.service.EnergyService;
import com.covalent.ifn.factory.IFactoryChannelSource;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;
import java.util.Set;

public class PoolConnectorBlockEntity extends AENetworkedBlockEntity implements appeng.api.upgrades.IUpgradeableObject {

    private static final String TAG_QUANTUM_CARD = "quantum_card";
    private static final String TAG_ENTANGLED = "entangled";

    private java.util.UUID connectorId = java.util.UUID.randomUUID();
    public java.util.UUID connectorId() { return connectorId; }

    public static final net.minecraft.resources.ResourceLocation BRIDGE_CARD =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("ae2wtlib", "quantum_bridge_card");
    private final appeng.api.upgrades.IUpgradeInventory upgrades;
    static final double IDLE_POWER = 1;
    private final PoolQuantumLink quantum = new PoolQuantumLink(this);
    private ItemStack entangled = ItemStack.EMPTY;

    public PoolConnectorBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.POOL_CONNECTOR.get(), pos, state);
        upgrades = appeng.api.upgrades.UpgradeInventories.forMachine(state.getBlock(), 1, this::quantumChanged);
        getMainNode().setIdlePowerUsage(IDLE_POWER).setFlags(GridFlags.REQUIRE_CHANNEL)
                .addService(IEnergyOverlayGridConnection.class, () -> energyOf(subnet()));
        local = createMainNode().setTagName("pool_lan").setInWorldNode(true)
                .setVisualRepresentation(state.getBlock().asItem()).setIdlePowerUsage(0)
                .setFlags(GridFlags.DENSE_CAPACITY)
                .addService(IEnergyOverlayGridConnection.class, () -> energyOf(getMainNode().getGrid()))
                .addService(IFactoryChannelSource.class, new IFactoryChannelSource() {
                    public int channelBudget() { return sharedBudget(); }
                    public java.util.List<IGridNode> admittedNodes() {
                        var result = new java.util.ArrayList<IGridNode>();
                        for (var member : admission().nodes()) {
                            if (member.hasFlag(GridFlags.REQUIRE_CHANNEL)) result.add(member);
                        }
                        return result;
                    }
                    public boolean sourceActive() {
                        var ports = PoolEthernet.members(subnet());
                        if (ports.isEmpty() || ports.getFirst() != PoolConnectorBlockEntity.this) return false;
                        return ports.size() == 1 ? getMainNode().isActive()
                                : ports.stream().anyMatch(PoolConnectorBlockEntity::hasEthernetUplink);
                    }
                });
        exposeLocal(getOrientation());
    }

    private final IManagedGridNode local;

    private static java.util.List<EnergyService> energyOf(IGrid grid) {
        return grid == null ? java.util.List.of() : java.util.List.of((EnergyService) grid.getEnergyService());
    }

    public IGrid subnet() { return local.getGrid(); }

    IGridNode localNode() { return local.getNode(); }

    public int sharedBudget() { return availableBudget(PoolEthernet.members(subnet())); }

    private int availableBudget(java.util.List<PoolConnectorBlockEntity> ports) {
        if (ports.size() == 1) return poolBudget();
        return ports.stream().filter(PoolConnectorBlockEntity::hasEthernetUplink)
                .mapToInt(PoolConnectorBlockEntity::poolBudget).sum();
    }

    @Override
    public void onReady() {
        super.onReady();
        local.create(level, worldPosition);
        var grid = getMainNode().getGrid();
        if (grid != null) for (var head : grid.getMachines(PoolControllerBlockEntity.class)) head.restoreWiredBinding(this);
        quantum.update(quantumCard(), entangled);
    }

    @Override
    public void onChunkUnloaded() {
        quantum.remove();
        local.destroy();
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        quantum.remove();
        local.destroy();
        super.setRemoved();
    }

    @Override
    public IGridNode getGridNode(Direction direction) {
        return direction == getOrientation().getSide(RelativeSide.FRONT)
                ? getMainNode().getNode() : local.getNode();
    }

    @Override
    protected void onOrientationChanged(BlockOrientation orientation) {
        if (quantum != null) quantum.reconsider();
        super.onOrientationChanged(orientation);
        if (local != null) exposeLocal(orientation);
    }

    private void exposeLocal(BlockOrientation orientation) {
        local.setExposedOnSides(EnumSet.complementOf(EnumSet.of(orientation.getSide(RelativeSide.FRONT))));
    }


    public int poolBudget() {
        return this.getBlockState().getBlock() instanceof PoolConnectorBlock block ? block.poolBudget() : 16;
    }

    public boolean overload() {
        return poolBudget() > 16;
    }


    private BlockPos boundController;

    public BlockPos controllerPos() {
        var remote = quantum.controller();
        return remote == null ? boundController : remote.getBlockPos();
    }

    BlockPos wiredControllerPos() {
        return boundController;
    }

    boolean hasWiredClaim() {
        if (boundController == null) return false;
        if (level == null || !level.isLoaded(boundController)) return true;
        var head = controller();
        if (head != null && head.connectors().contains(worldPosition)) return true;
        setControllerPos(null);
        return false;
    }

    public void setControllerPos(BlockPos pos) {
        if (java.util.Objects.equals(boundController, pos)) return;
        boundController = pos;
        quantum.reconsider();
        if (getMainNode().getGrid() != null) getMainNode().getGrid().getPathingService().repath();
        this.setChanged();
    }

    public PoolControllerBlockEntity controller() {
        if (quantum.controller() != null) return quantum.controller();
        if (this.level == null || boundController == null || !level.isLoaded(boundController)) {
            return null;
        }
        return this.level.getBlockEntity(boundController) instanceof PoolControllerBlockEntity controller
                ? controller : null;
    }

    public boolean inPool() {
        PoolControllerBlockEntity controller = controller();
        return controller != null && (quantum.controller() == controller || controller.connectors().contains(worldPosition));
    }


    public boolean mainNetConnected() {
        var node = getMainNode().getNode();
        return node != null && !node.getConnections().isEmpty();
    }

    public record Admission(int devices, int demand, int occupied, Set<IGridNode> nodes) {
        private static final Admission EMPTY = new Admission(0, 0, 0, Set.of());
    }

    private long admissionTick = Long.MIN_VALUE;
    private IGrid admissionGrid;
    private int admissionBudget;
    private Admission admissionSnapshot = Admission.EMPTY;

    public Admission admission() {
        var grid = subnet();
        var ports = PoolEthernet.members(grid);
        if (level == null || ports.isEmpty()) return Admission.EMPTY;
        return ports.getFirst().cachedAdmission(grid, availableBudget(ports));
    }

    private Admission cachedAdmission(IGrid grid, int budget) {
        long now = level.getGameTime();
        if (now != admissionTick || admissionGrid != grid || admissionBudget != budget) {
            admissionSnapshot = measure(grid, budget);
            admissionGrid = grid;
            admissionTick = now;
            admissionBudget = budget;
        }
        return admissionSnapshot;
    }

    private Admission measure(IGrid grid, int budget) {
        var nodes = new java.util.ArrayList<IGridNode>();
        for (var node : grid.getNodes()) {
            if (!(node.getOwner() instanceof PoolConnectorBlockEntity) && (node.hasFlag(GridFlags.REQUIRE_CHANNEL)
                    || node.getService(appeng.api.networking.ticking.IGridTickable.class) != null
                    && com.covalent.ifn.factory.ChannelGate.addressEndpoint(node))) nodes.add(node);
        }
        nodes.sort(java.util.Comparator.<IGridNode>comparingInt(n -> worldPosition.distManhattan(positionOf(n)))
                .thenComparing(this::positionOf));
        var byMember = new java.util.LinkedHashMap<Object, java.util.List<IGridNode>>();
        var assigned = new java.util.HashSet<IGridNode>();
        for (var node : nodes) {
            if (!assigned.add(node)) continue;
            Object key = positionOf(node);
            if (node.getOwner() instanceof appeng.me.cluster.IAEMultiBlock<?> part) {
                var cluster = part.getCluster();
                if (cluster != null && !cluster.isDestroyed()) key = cluster;
            }
            var group = byMember.computeIfAbsent(key, ignored -> new java.util.ArrayList<>());
            group.add(node);
            var multi = node.getService(appeng.api.networking.IGridMultiblock.class);
            if (multi != null) multi.getMultiblockNodes().forEachRemaining(part -> {
                if (part != null && part.getGrid() == grid && assigned.add(part)) group.add(part);
            });
        }
        int occupied = 0, demand = 0;
        var admitted = new java.util.LinkedHashSet<IGridNode>();
        for (var entry : byMember.entrySet()) {
            int cost = entry.getKey() instanceof appeng.me.cluster.IAECluster cluster
                    ? PoolSlotCost.of(cluster) : 1;
            demand = Math.toIntExact(Math.min(Integer.MAX_VALUE, (long) demand + cost));
            if (cost <= budget - occupied) {
                occupied += cost;
                admitted.addAll(entry.getValue());
            }
        }
        return new Admission(byMember.size(), demand, occupied, java.util.Collections.unmodifiableSet(admitted));
    }

    private BlockPos positionOf(IGridNode node) {
        var be = com.covalent.ifn.factory.ChannelGate.blockEntityOf(node.getOwner());
        return be == null ? worldPosition : be.getBlockPos();
    }

    public boolean admits(IGridNode member) {
        var grid = subnet();
        return member != null && grid != null && member.getGrid() == grid && onlineInPool()
                && admission().nodes().contains(member);
    }

    public appeng.api.storage.MEStorage admittedStorage() {
        var grid = subnet();
        if (!onlineInPool() || grid == null) return null;
        var admission = admission();
        if (admission.demand() == admission.occupied()) return grid.getStorageService().getInventory();
        var storage = new appeng.me.storage.NetworkStorage();
        for (var node : admission.nodes()) {
            var provider = node.getService(appeng.api.storage.IStorageProvider.class);
            if (provider != null && node.isActive()) {
                provider.mountInventories((inventory, priority) -> storage.mount(priority, inventory));
            }
        }
        return storage;
    }

    public boolean onlineInPool() {
        var ports = PoolEthernet.members(subnet());
        return ports.size() == 1 ? hasPoolUplink() : !ports.isEmpty() && hasEthernetUplink();
    }

    private boolean hasEthernetUplink() {
        if (!hasPoolUplink()) return false;
        if (quantumPaired()) return true;
        var node = getMainNode().getNode();
        return node.getConnections().stream().anyMatch(edge -> edge.isInWorld()
                && !(edge.getOtherSide(node).getOwner() instanceof PoolConnectorBlockEntity));
    }

    private boolean hasPoolUplink() {
        var pool = controller();
        return pool != null && inPool() && getMainNode().isActive()
                && pool.getMainNode().getGrid() == getMainNode().getGrid()
                && pool.statusKey().equals("online");
    }


    @Override
    public appeng.api.upgrades.IUpgradeInventory getUpgrades() {
        return upgrades;
    }

    public ItemStack quantumCard() {
        return upgrades.getStackInSlot(0);
    }

    public ItemStack entangledQuantum() {
        return this.entangled;
    }

    private void quantumChanged() {
        quantum.update(quantumCard(), entangled);
        setChanged();
    }

    public PoolQuantumLink.State quantumState() {
        return quantum.state(quantumCard(), entangled);
    }

    public void setQuantumCard(ItemStack stack) {
        upgrades.setItemDirect(0, stack.copyWithCount(stack.isEmpty() ? 0 : 1));
        this.setChanged();
        this.markForUpdate();
    }

    public void setEntangledQuantum(ItemStack stack) {
        this.entangled = stack.copyWithCount(stack.isEmpty() ? 0 : 1);
        quantumChanged();
        this.markForUpdate();
    }

    public static boolean bridgeCardAvailable() {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(BRIDGE_CARD);
    }

    public boolean quantumPaired() {
        return quantum.controller() != null;
    }

    public String statusKey() {
        if (!mainNetConnected()) return "offline";
        if (controllerPos() == null) return "unbound";
        var pool = controller();
        if (pool == null || !inPool()) return "waiting";
        if (!pool.statusKey().equals("online")) return pool.statusKey();
        if (!onlineInPool()) return "offline";
        return admission().demand() > admission().occupied() ? "full" : "online";
    }

    public String statusText() {
        return net.minecraft.network.chat.Component.translatable("gui.ifn.pool.state." + statusKey()).getString();
    }

    @Override
    public void addAdditionalDrops(net.minecraft.world.level.Level world, BlockPos pos, java.util.List<ItemStack> drops) {
        super.addAdditionalDrops(world, pos, drops);
        if (!quantumCard().isEmpty()) drops.add(quantumCard().copy());
        if (!entangled.isEmpty()) drops.add(entangled.copy());
    }

    @Override
    public void clearContent() {
        super.clearContent();
        upgrades.setItemDirect(0, ItemStack.EMPTY);
        entangled = ItemStack.EMPTY;
        setChanged();
    }


    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        local.saveToNBT(tag);
        tag.putUUID("connector_id", connectorId);
        if (!quantumCard().isEmpty()) {
            tag.put(TAG_QUANTUM_CARD, quantumCard().save(registries));
        }
        if (!entangled.isEmpty()) {
            tag.put(TAG_ENTANGLED, entangled.save(registries));
        }
        if (boundController != null) {
            tag.putLong("ctrl_pos", boundController.asLong());
        }
    }

    @Override
    public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        quantum.remove();
        super.loadTag(tag, registries);
        local.loadFromNBT(tag);
        if (tag.hasUUID("connector_id")) connectorId = tag.getUUID("connector_id");
        upgrades.setItemDirect(0, ItemStack.parseOptional(registries, tag.getCompound(TAG_QUANTUM_CARD)));
        entangled = ItemStack.parseOptional(registries, tag.getCompound(TAG_ENTANGLED));
        boundController = tag.contains("ctrl_pos") ? BlockPos.of(tag.getLong("ctrl_pos")) : null;
        quantum.update(quantumCard(), entangled);
        quantum.reconsider();
    }

    @Override
    public Set<Direction> getGridConnectableSides(appeng.api.orientation.BlockOrientation orientation) {
        return EnumSet.of(orientation.getSide(RelativeSide.FRONT));
    }
}
