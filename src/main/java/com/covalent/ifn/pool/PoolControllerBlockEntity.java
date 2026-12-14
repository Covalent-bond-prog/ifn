package com.covalent.ifn.pool;

import appeng.api.networking.GridFlags;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.IStorageMounts;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public class PoolControllerBlockEntity extends AENetworkedBlockEntity implements IStorageProvider {

    private final com.covalent.ifn.loom.LoomPoolPrograms loomPrograms=new com.covalent.ifn.loom.LoomPoolPrograms(this);
    public com.covalent.ifn.loom.LoomPoolPrograms loomPrograms() { return loomPrograms; }

    public static final int SLOT_COUNT = 9;

    public enum SlotMode {
        EMPTY,
        WIRED,
        QUANTUM
    }

    private final PoolQuantumLink[] quantumLinks = new PoolQuantumLink[SLOT_COUNT];
    private final ItemStack[] linkCards = new ItemStack[SLOT_COUNT];
    private final ItemStack[] quantumSingularities = new ItemStack[SLOT_COUNT];
    private final BlockPos[] boundPositions = new BlockPos[SLOT_COUNT];

    public List<BlockPos> connectors() {
        List<BlockPos> result = new ArrayList<>();
        for (ItemStack card : linkCards) {
            BlockPos pos = resolveConnectorPos(card);
            if (pos != null && matchesDimension(card) && !result.contains(pos)) result.add(pos);
        }
        return result;
    }

    public int boundConnectorCount() {
        int count = connectors().size();
        for (var link : quantumLinks) {
            if (link.connector() != null) count++;
        }
        return count;
    }

    void restoreWiredBinding(PoolConnectorBlockEntity port) {
        if (port.wiredControllerPos() != null || level != port.getLevel()) return;
        for (int i = 0; i < SLOT_COUNT; i++) {
            var card = linkCards[i];
            if (card.has(com.covalent.ifn.registry.IfnAttachments.CARD_MAC.get()) && matchesDimension(card)
                    && port.getBlockPos().equals(resolveConnectorPos(card))) {
                boundPositions[i] = port.getBlockPos();
                port.setControllerPos(worldPosition);
                return;
            }
        }
    }

    public List<PoolConnectorBlockEntity> loadedConnectors() {
        var result = new java.util.LinkedHashSet<PoolConnectorBlockEntity>();
        for (BlockPos pos : connectors()) {
            var connector = loadedConnector(pos);
            if (connector != null && connector.controller() == this) result.add(connector);
        }
        for (var link : quantumLinks) {
            if (link.connector() != null) result.add(link.connector());
        }
        return List.copyOf(result);
    }

    public PoolQuantumLink.State quantumState(int slot) {
        return quantumLinks[slot].state(linkCards[slot], quantumSingularities[slot]);
    }

    public long ethernetGroups() {
        var groups = new java.util.HashMap<appeng.api.networking.IGrid, Integer>();
        long result = 0;
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            var port = quantumLinks[slot].connector();
            var pos = resolveConnectorPos(linkCards[slot]);
            if (port == null && pos != null && matchesDimension(linkCards[slot])) port = loadedConnector(pos);
            if (port == null || port.controller() != this) continue;
            var lan = port.subnet();
            if (lan == null) continue;
            Integer group = groups.get(lan);
            if (group == null) {
                group = PoolEthernet.members(lan).size() >= 2 ? slot + 1 : 0;
                groups.put(lan, group);
            }
            result |= (long) group << (4 * slot);
        }
        return result;
    }

    public boolean matchesDimension(ItemStack card) {
        var data = card.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
        return !data.contains("pool_connector_dimension") || level != null
                && level.dimension().location().toString().equals(data.getString("pool_connector_dimension"));
    }

    private PoolConnectorBlockEntity loadedConnector(BlockPos pos) {
        return level != null && level.isLoaded(pos)
                && level.getBlockEntity(pos) instanceof PoolConnectorBlockEntity connector ? connector : null;
    }

    public String addressText() {
        var address = getData(com.covalent.ifn.registry.IfnAttachments.DEVICE_ADDRESS);
        return address.present() ? address.ipText() : "";
    }

    public String statusKey() {
        var grid = getMainNode().getGrid();
        if (grid == null || !com.covalent.ifn.factory.RootServerDetector.isRootServer(grid)) return "no_root";
        if (!(getMainNode().getNode() instanceof appeng.me.GridNode node)
                || com.covalent.ifn.factory.ChannelGate.reason(node) != com.covalent.ifn.factory.ChannelGate.Deny.NONE)
            return "no_ip";
        return getMainNode().isActive() ? "online" : "offline";
    }

    public int connectedCount() {
        int count = 0;
        for (var connector : loadedConnectors()) {
            if (connector.onlineInPool()) count++;
        }
        return count;
    }

    public int channelBudget() {
        int budget = 0;
        for (var connector : loadedConnectors()) {
            if (connector.onlineInPool()) budget += connector.poolBudget();
        }
        return budget;
    }

    public PoolControllerBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.POOL_CONTROLLER.get(), pos, state);
        for (int i = 0; i < SLOT_COUNT; i++) {
            quantumLinks[i] = new PoolQuantumLink(this);
            linkCards[i] = ItemStack.EMPTY;
            quantumSingularities[i] = ItemStack.EMPTY;
        }
        this.getMainNode()
                .setIdlePowerUsage(4.0)
                .setFlags(GridFlags.REQUIRE_CHANNEL)
                .addService(appeng.api.networking.crafting.ICraftingProvider.class,loomPrograms)
                .addService(IStorageProvider.class, this);
    }

    @Override
    public void onReady() {
        super.onReady();
        for (int i = 0; i < SLOT_COUNT; i++) quantumLinks[i].update(linkCards[i], quantumSingularities[i]);
        var grid = getMainNode().getGrid();
        if (grid != null) for (var port : grid.getMachines(PoolConnectorBlockEntity.class)) restoreWiredBinding(port);
    }

    @Override
    public void onChunkUnloaded() {
        for (var link : quantumLinks) link.remove();
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        for (var link : quantumLinks) link.remove();
        super.setRemoved();
    }

    @Override
    public void mountInventories(IStorageMounts mounts) {
        if (level != null && !level.isClientSide) mounts.mount(new PoolStorage(this), 0);
    }


    public SlotMode slotMode(int slot) {
        return detectModePublic(linkCards[slot]);
    }

    public ItemStack getLinkCard(int slot) {
        return linkCards[slot];
    }

    public ItemStack getQuantumSingularity(int slot) {
        return quantumSingularities[slot];
    }

    public boolean acceptsLink(int slot, ItemStack card) {
        var mode = detectModePublic(card);
        if (mode == SlotMode.EMPTY) return false;
        if (!quantumSingularities[slot].isEmpty() && mode != SlotMode.QUANTUM) return false;
        if (mode == SlotMode.QUANTUM) return true;
        BlockPos pos = resolveConnectorPos(card);
        if (pos == null || !matchesDimension(card)) return false;
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (i != slot && pos.equals(resolveConnectorPos(linkCards[i]))) return false;
        }
        if (level == null || level.isClientSide) return true;
        var connector = loadedConnector(pos);
        var data = card.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
        if (connector != null && !card.has(com.covalent.ifn.registry.IfnAttachments.CARD_MAC.get()) && data.hasUUID("pool_connector_id")
                && !data.getUUID("pool_connector_id").equals(connector.connectorId())) return false;
        var grid = getMainNode().getGrid();
        if (connector == null || grid == null || grid != connector.getMainNode().getGrid()
                || !com.covalent.ifn.factory.RootServerDetector.isRootServer(grid)) return false;
        BlockPos prior = connector.wiredControllerPos();
        if (prior == null || prior.equals(worldPosition)) return true;
        if (!level.isLoaded(prior)) return false;
        return !(level.getBlockEntity(prior) instanceof PoolControllerBlockEntity other)
                || !other.connectors().contains(pos);
    }

    void setLink(int slot, ItemStack stack) {
        BlockPos previous = boundPositions[slot];
        boundPositions[slot] = resolveConnectorPos(stack);
        linkCards[slot] = stack.copy();
        if (level == null || level.isClientSide) return;
        if (previous != null && !connectors().contains(previous)) {
            var connector = loadedConnector(previous);
            if (connector != null && worldPosition.equals(connector.wiredControllerPos())) connector.setControllerPos(null);
        }
        var next = resolveConnectorPos(stack);
        var connector = next == null ? null : loadedConnector(next);
        if (connector != null && matchesDimension(stack)) connector.setControllerPos(worldPosition);
        quantumLinks[slot].update(linkCards[slot], quantumSingularities[slot]);
        setChanged();
        IStorageProvider.requestUpdate(getMainNode());
    }

    void setSingularity(int slot, ItemStack stack) {
        quantumSingularities[slot] = stack.copy();
        quantumLinks[slot].update(linkCards[slot], quantumSingularities[slot]);
        setChanged();
    }

    @Override
    public void addAdditionalDrops(net.minecraft.world.level.Level world, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(world, pos, drops);
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (!linkCards[i].isEmpty()) drops.add(linkCards[i].copy());
            if (!quantumSingularities[i].isEmpty()) drops.add(quantumSingularities[i].copy());
        }
    }

    @Override
    public void clearContent() {
        super.clearContent();
        for (int i = 0; i < SLOT_COUNT; i++) {
            setLink(i, ItemStack.EMPTY);
            setSingularity(i, ItemStack.EMPTY);
        }
    }


    public static SlotMode detectModePublic(ItemStack card) {

        if (card.isEmpty()) return SlotMode.EMPTY;
        String fullId = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(card.getItem()).toString();
        if (fullId.equals("ae2:memory_card")) {
            return SlotMode.WIRED;
        }
        if (fullId.equals("ae2wtlib:quantum_bridge_card")) {
            return SlotMode.QUANTUM;
        }
        return SlotMode.EMPTY;
    }

    private BlockPos resolveConnectorPos(ItemStack card) {
        BlockPos hint = readConnectorPos(card);
        Long mac = card.get(com.covalent.ifn.registry.IfnAttachments.CARD_MAC.get());
        if (hint == null || mac == null || level == null || level.isClientSide) return hint;
        var known = loadedConnector(hint);
        if (known != null && com.covalent.ifn.net.NetworkIdentity.mac(known) == mac) return hint;
        var grid = getMainNode().getGrid();
        if (grid != null) for (var connector : grid.getMachines(PoolConnectorBlockEntity.class)) {
            if (connector.getLevel() == level && connector.getMainNode().getGrid() == grid &&
                    com.covalent.ifn.net.NetworkIdentity.mac(connector) == mac) return connector.getBlockPos();
        }
        return null;
    }

    public static BlockPos readConnectorPos(ItemStack card) {
        if (detectModePublic(card) != SlotMode.WIRED) return null;
        CompoundTag tag = card.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA) != null
                ? card.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag()
                : new CompoundTag();
        if (tag.contains("pool_connector_pos")) {
            int[] xyz = tag.getIntArray("pool_connector_pos");
            if (xyz.length == 3) return new BlockPos(xyz[0], xyz[1], xyz[2]);
        }
        return null;
    }


    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag cards = new ListTag();
        ListTag quanta = new ListTag();
        for (int i = 0; i < SLOT_COUNT; i++) {
            cards.add(linkCards[i].isEmpty() ? new CompoundTag() : (CompoundTag) linkCards[i].save(registries));
            quanta.add(quantumSingularities[i].isEmpty() ? new CompoundTag() : (CompoundTag) quantumSingularities[i].save(registries));
        }
        tag.put("link_cards", cards);
        tag.put("quanta", quanta);
    }

    @Override
    public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        for (var link : quantumLinks) link.remove();
        super.loadTag(tag, registries);
        ListTag cards = tag.getList("link_cards", Tag.TAG_COMPOUND);
        ListTag quanta = tag.getList("quanta", Tag.TAG_COMPOUND);
        for (int i = 0; i < SLOT_COUNT; i++) {
            CompoundTag ct = cards.getCompound(i);
            linkCards[i] = ct.isEmpty() ? ItemStack.EMPTY : ItemStack.parse(registries, ct).orElse(ItemStack.EMPTY);
        }
        for (int i = 0; i < SLOT_COUNT; i++) {
            CompoundTag qt = quanta.getCompound(i);
            quantumSingularities[i] = qt.isEmpty() ? ItemStack.EMPTY : ItemStack.parse(registries, qt).orElse(ItemStack.EMPTY);
        }
        for (int i = 0; i < SLOT_COUNT; i++) {
            boundPositions[i] = resolveConnectorPos(linkCards[i]);
            quantumLinks[i].update(linkCards[i], quantumSingularities[i]);
        }
    }

    @Override
    public Set<Direction> getGridConnectableSides(appeng.api.orientation.BlockOrientation orientation) {
        return EnumSet.allOf(Direction.class);
    }
}
