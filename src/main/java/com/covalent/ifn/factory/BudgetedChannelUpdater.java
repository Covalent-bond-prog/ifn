package com.covalent.ifn.factory;

import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridConnectionVisitor;
import appeng.api.networking.IGridNode;
import appeng.me.pathfinding.IPathItem;

import java.util.Set;

public class BudgetedChannelUpdater implements IGridConnectionVisitor {

    private final Set<IGridNode> granted;

    public BudgetedChannelUpdater(Set<IGridNode> granted) {
        this.granted = granted;
    }

    @Override
    public boolean visitNode(IGridNode n) {
        if (n instanceof IPathItem item) {
            int channels = this.granted.contains(n) ? 1 : 0;
            item.setAdHocChannels(channels);
        }
        return true;
    }

    @Override
    public void visitConnection(IGridConnection gcc) {
        if (gcc instanceof IPathItem item) {
            item.setAdHocChannels(this.granted.isEmpty() ? 0 : 1);
        }
    }
}
