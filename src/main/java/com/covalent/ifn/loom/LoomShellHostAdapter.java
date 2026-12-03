package com.covalent.ifn.loom;

import com.covalent.ifn.factory.FactoryBus;
import com.covalent.ifn.block.FactoryControllerPanelBlockEntity;
import com.covalent.ifn.pool.PoolControllerBlockEntity;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.registry.IfnAttachments;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

public class LoomShellHostAdapter implements ILoomShellHost {

    private final FactoryControllerPanelBlockEntity panel;

    public LoomShellHostAdapter(FactoryControllerPanelBlockEntity panel) {
        this.panel = panel;
    }

    @Override
    public boolean loomFactoryFormed() {
        return panel.formed();
    }

    @Override
    public String loomFactoryAddress() {
        DeviceAddress addr = panel.getData(IfnAttachments.DEVICE_ADDRESS);
        return addr.present() ? addr.ipText() : "";
    }

    @Override
    public BlockPos loomPoolController() {
        var controller = attachedPool();
        return controller == null ? null : controller.getBlockPos();
    }

    private LoomMachine machine() {
        if (!panel.formed() || panel.shape()==null || panel.getLevel()==null) return null;
        var shape=panel.shape();
        for (var pos:com.covalent.ifn.factory.FactoryPattern.parts(shape.origin(),shape.rotation())) {
            if (panel.getLevel().getBlockEntity(pos) instanceof com.covalent.ifn.block.FactoryRouterBlockEntity router) {
                try { return LoomMachine.at(router); }
                catch (java.io.IOException unavailable) { return null; }
            }
        }
        return null;
    }

    private PoolControllerBlockEntity attachedPool() {
        var machine=machine();
        if (machine==null) return null;
        return com.covalent.ifn.pool.PoolIp.findPoolController(machine.router());
    }

    @Override
    public LoomCapabilities loomCapabilities() {
        var machine=machine();
        if (machine==null) return new LoomCapabilities(0,0,0,0);
        var pool=com.covalent.ifn.pool.PoolIp.findPoolController(machine.router());
        List<LoomCompute.Source> sources;
        try {
            sources=LoomCompute.discover(machine.mainGrid()).select(machine.computePolicy());
        } catch (java.io.IOException unavailable) {
            sources=List.of();
        }
        int cells=com.covalent.ifn.storage.CellStats.of(machine.drive()).usedSlots;
        long parallel=sources.stream().mapToLong(LoomCompute.Source::parallel).sum();
        long units=sources.stream().mapToLong(LoomCompute.Source::cuPerTick).sum();
        return new LoomCapabilities(pool==null ? 0 : pool.channelBudget(),cells,
                (int)Math.min(Integer.MAX_VALUE,parallel),(int)Math.min(Integer.MAX_VALUE,units));
    }

    @Override
    public List<LoomDeviceView> loomDevices() {
        List<LoomDeviceView> devices = new ArrayList<>();
        if (!panel.formed() || panel.shape() == null || panel.getLevel() == null) {
            return devices;
        }
        FactoryBus bus = panel.bus();
        if (bus == null) return devices;
        for (FactoryBus.Member m : bus.members()) {
            String state = bus.stateOf(m.pos()).name().toLowerCase();
            String addr = m.address() == 0 ? "" : DeviceAddress.text(m.address());
            devices.add(new LoomDeviceView(m.name(), m.pos(), addr, state, m.channels()));
        }
        return devices;
    }
}
