package com.covalent.ifn.factory;

import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeService;

public interface IFactoryChannelSource extends IGridNodeService {

    int channelBudget();

    boolean sourceActive();
    default java.util.List<appeng.api.networking.IGridNode> admittedNodes() { return null; }
}
