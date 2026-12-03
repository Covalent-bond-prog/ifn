package com.covalent.ifn.loom;

import java.util.List;

public interface ILoomShellHost {

    boolean loomFactoryFormed();

    String loomFactoryAddress();

    net.minecraft.core.BlockPos loomPoolController();

    LoomCapabilities loomCapabilities();

    List<LoomDeviceView> loomDevices();

    record LoomDeviceView(
            String name,
            net.minecraft.core.BlockPos pos,
            String address,
            String state,
            int channels
    ) {
    }

    record LoomCapabilities(
            int channelBudget,
            int storageCells,
            int parallelUnits,
            int computeUnits
    ) {
    }
}
