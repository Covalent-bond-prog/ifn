package com.covalent.ifn.factory;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridServiceProvider;
import appeng.api.networking.pathing.IPathingService;
import appeng.me.GridNode;
import appeng.me.pathfinding.ChannelFinalizer;
import com.covalent.ifn.IfnAdvancement;
import com.covalent.ifn.block.RootControllerUnitBlockEntity;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import appeng.api.networking.GridFlags;
import com.covalent.ifn.block.DhcpService;
import com.covalent.ifn.net.BridgeChannels;
import com.covalent.ifn.net.WirelessLinks;
import java.util.Map;

public class IfnChannelService implements IIfnChannelService, IGridServiceProvider {

    private final IGrid grid;
    private int lastGranted = 0;
    private int advancementCooldown;
    private boolean joinedAddressesPending;
    private final Map<IGridNode, IFactoryChannelSource> sources = new LinkedHashMap<>();
    private final Set<IGridNode> joining = new LinkedHashSet<>();
    private Set<IGridNode> applied;

    public IfnChannelService(IGrid grid, IPathingService pathing) {
        this.grid = grid;
    }

    @Override
    public int grantedChannels() {
        return this.lastGranted;
    }

    @Override
    public void addNode(IGridNode node, CompoundTag savedData) {
        applied = null;
        var source = node.getService(IFactoryChannelSource.class);
        if (source != null) sources.put(node, source);
        WirelessLinks.track(node);
        if (!ChannelGate.addressEndpoint(node)) return;
        var address = ChannelGate.addressOfOwner(node.getOwner());
        if (address != null && address.present()) joinedAddressesPending = true;
        else joining.add(node);
    }

    @Override
    public void removeNode(IGridNode node) {
        applied = null;
        BridgeChannels.forget(grid);
        sources.remove(node);
        joining.remove(node);
        WirelessLinks.untrack(node);
    }

    public void beforePathing() {
        if (joining.isEmpty()) return;
        var batch = List.copyOf(joining);
        joining.clear();
        if (ChannelGate.addressingEnabled(grid)) DhcpService.assignJoining(grid, batch);
    }

    public void onReboot() {
        applied = null;
        BridgeChannels.forget(grid);
    }

    private void checkJoinedAddresses() {
        var firstByIp = new HashMap<Integer, IGridNode>();
        boolean collision = false;
        for (var node : grid.getNodes()) {
            var device = ChannelGate.blockEntityOf(node.getOwner());
            var address = ChannelGate.addressOfOwner(node.getOwner());
            if (address == null || !address.present()) continue;
            var first = firstByIp.putIfAbsent(address.address(), node);
            if (first != null && ChannelGate.blockEntityOf(first.getOwner()) != device) {
                IfnAdvancement.IP_CONFLICT.awardOwner(first);
                IfnAdvancement.IP_CONFLICT.awardOwner(node);
                collision = true;
            }
        }
        if (collision) {
            for (var root : grid.getMachines(RootControllerUnitBlockEntity.class)) {
                IfnAdvancement.IP_CONFLICT.awardOwner(root.getMainNode().getNode());
            }
        }
    }

    @Override
    public void onServerEndTick() {
        for (var node : grid.getMachineNodes(RootControllerUnitBlockEntity.class)) {
            var root = (RootControllerUnitBlockEntity) node.getOwner();
            if (root.overloaded() && root.globalActive()) root.dhcp().tick();
        }
        if (joinedAddressesPending) {
            joinedAddressesPending = false;
            if (ChannelGate.addressingEnabled(grid)) checkJoinedAddresses();
        }
        if (--advancementCooldown <= 0) {
            advancementCooldown = 20;
            for (var root : grid.getMachines(RootControllerUnitBlockEntity.class)) {
                root.checkNetworkOwner();
            }
        }
        int budget = 0;
        int active = 0;
        IFactoryChannelSource single = null;
        for (var source : sources.values()) {
            if (!source.sourceActive()) continue;
            single = source;
            active++;
            budget += source.channelBudget();
        }
        if (active == 0) {
            if (applied != null) grid.getPathingService().repath();
            applied = null;
            lastGranted = 0;
            return;
        }

        List<IGridNode> consumers = active == 1 ? single.admittedNodes() : null;
        if (consumers == null) {
            consumers = new ArrayList<>();
            for (var node : grid.getNodes()) {
                if (node.hasFlag(GridFlags.REQUIRE_CHANNEL)) consumers.add(node);
            }
            consumers.sort(Comparator.comparingLong(IfnChannelService::sortKey));
            if (consumers.size() > budget) consumers = consumers.subList(0, budget);
        }
        var granted = new java.util.HashSet<>(consumers);
        if (granted.equals(applied)) return;
        applied = granted;
        lastGranted = granted.size();
        BridgeChannels.forget(grid);
        grid.getPivot().beginVisit(new BudgetedChannelUpdater(granted));
        grid.getPivot().beginVisit(new ChannelFinalizer());
    }

    private static long sortKey(IGridNode node) {
        if (node instanceof GridNode gridNode
                && gridNode.getOwner() instanceof net.minecraft.world.level.block.entity.BlockEntity be) {
            return be.getBlockPos().asLong();
        }
        return 0L;
    }
}
