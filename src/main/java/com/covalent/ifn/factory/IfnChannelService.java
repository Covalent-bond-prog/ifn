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
import java.util.Map;

public class IfnChannelService implements IIfnChannelService, IGridServiceProvider {

    private final IGrid grid;
    private int lastGranted = 0;
    private boolean budgetApplied;
    private int advancementCooldown;
    private boolean joinedAddressesPending;

    public IfnChannelService(IGrid grid, IPathingService pathing) {
        this.grid = grid;
    }

    @Override
    public int grantedChannels() {
        return this.lastGranted;
    }

    @Override
    public void addNode(IGridNode node, CompoundTag savedData) {
        var address = ChannelGate.addressOfOwner(node.getOwner());
        if (address != null && address.present()) joinedAddressesPending = true;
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
        List<Source> sources = findSources();
        if (sources.isEmpty()) {
            if (budgetApplied) grid.getPathingService().repath();
            budgetApplied = false;
            this.lastGranted = 0;
            return;
        }

        int budget = 0;
        for (Source source : sources) {
            budget += source.budget();
        }

        List<IGridNode> consumers = new ArrayList<>();
        for (IGridNode node : grid.getNodes()) {
            if (node.hasFlag(appeng.api.networking.GridFlags.REQUIRE_CHANNEL)) consumers.add(node);
        }
        consumers.sort(Comparator.comparingLong(IfnChannelService::sortKey));
        Map<IGridNode, Integer> granted = new HashMap<>();
        if (sources.size() == 1) {
            var admitted = sources.get(0).node().getService(IFactoryChannelSource.class).admittedNodes();
            if (admitted != null) {
                consumers = admitted;
                budget = admitted.size();
            }
        }
        for (IGridNode node : consumers) {
            if (granted.size() >= budget) break;
            granted.put(node, 1);
        }
        budgetApplied = true;
        this.lastGranted = granted.size();

        BudgetedChannelUpdater updater = new BudgetedChannelUpdater(granted);
        this.grid.getPivot().beginVisit(updater);
        this.grid.getPivot().beginVisit(new ChannelFinalizer());
    }

    private static long sortKey(IGridNode node) {
        if (node instanceof GridNode gridNode
                && gridNode.getOwner() instanceof net.minecraft.world.level.block.entity.BlockEntity be) {
            return be.getBlockPos().asLong();
        }
        return 0L;
    }

    private List<Source> findSources() {
        List<Source> sources = new ArrayList<>();
        for (IGridNode node : this.grid.getNodes()) {
            IFactoryChannelSource source = node.getService(IFactoryChannelSource.class);
            if (source != null && source.sourceActive()) {
                sources.add(new Source(node, source.channelBudget()));
            }
        }
        return sources;
    }

    private record Source(IGridNode node, int budget) {
    }
}
