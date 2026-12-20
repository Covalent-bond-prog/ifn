package com.covalent.ifn.api.compute;

import appeng.api.networking.IGridNodeService;

@FunctionalInterface
public interface ComputeProvider extends IGridNodeService {

    int offeredCuPerTick();
}
