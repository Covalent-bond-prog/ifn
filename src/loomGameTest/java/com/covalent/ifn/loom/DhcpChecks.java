package com.covalent.ifn.loom;

import appeng.core.definitions.AEBlocks;
import com.covalent.ifn.block.NetworkRouterBlock;
import com.covalent.ifn.block.NetworkRouterBlockEntity;
import com.covalent.ifn.block.NetworkSwitchBlockEntity;
import com.covalent.ifn.block.RootControllerUnitBlockEntity;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.net.DhcpPool;
import com.covalent.ifn.net.NetworkIdentity;
import com.covalent.ifn.net.NetworkTopology;
import com.covalent.ifn.registry.IfnAttachments;
import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;

final class DhcpChecks {
    static void changePrefix(GameTestHelper test) {
        var level = test.getLevel();
        var rootPos = new BlockPos(2, 1, 2);
        var routerPos = rootPos.east();
        var cablePos = routerPos.east();
        var switchPos = cablePos.east();
        var machinePos = switchPos.east();
        test.setBlock(rootPos, IfnBlocks.ROOT_CONTROLLER_UNIT.get());
        LoomGameFactory.battery(test.getLevel(),test.absolutePos(rootPos.west()));
        test.setBlock(routerPos, IfnBlocks.NETWORK_ROUTER_L3.get().defaultBlockState()
                .setValue(NetworkRouterBlock.FACING, Direction.WEST));
        test.setBlock(switchPos, IfnBlocks.NETWORK_SWITCH.get().defaultBlockState()
                .setValue(NetworkRouterBlock.FACING, Direction.WEST));
        test.setBlock(machinePos, AEBlocks.INSCRIBER.block());
        var cable = appeng.api.parts.PartHelper.setPart(level,test.absolutePos(cablePos),null,
                net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level),
                appeng.core.definitions.AEParts.SMART_CABLE.item(appeng.api.util.AEColor.TRANSPARENT));
        test.assertTrue(cable != null,"Place smart cable");
        test.runAfterDelay(14, () -> {
            var root = (RootControllerUnitBlockEntity) level.getBlockEntity(test.absolutePos(rootPos));
            var router = (NetworkRouterBlockEntity) level.getBlockEntity(test.absolutePos(routerPos));
            var port = (NetworkSwitchBlockEntity) level.getBlockEntity(test.absolutePos(switchPos));
            var machine = level.getBlockEntity(test.absolutePos(machinePos));
            int base = DeviceAddress.parse("192.168.42.0");
            int wan = DeviceAddress.parse("10.0.0.45");
            long mac = NetworkIdentity.mac(router);
            router.clearLeases();
            router.setSubnet(base, 24);
            test.assertTrue(root.lease(mac, wan), "Router WAN lease");
            router.setData(IfnAttachments.DEVICE_ADDRESS, new DeviceAddress(wan, root.prefixLength(), root.gatewayOf(wan), mac));
            NetworkTopology.repath(router.wan());
            test.runAfterDelay(100, () -> {
                var before = machine.getData(IfnAttachments.DEVICE_ADDRESS);
                var leases = router.leaseSnapshot();
                test.assertTrue(port.uplinkReady() && leases.size() == 2 && before.prefix() == 24
                        && machine.getData(IfnAttachments.DHCP_LEASE), "Initial DHCP leases");
                router.clearLeases();
                router.setSubnet(base, 25);
                NetworkTopology.repath(router.lan());
                test.runAfterDelay(120, () -> {
                    test.assertTrue(router.leaseSnapshot().equals(leases), "Retain existing MAC and IP pairs");
                    test.assertTrue(router.dhcp().config().pools().equals(java.util.List.of(new DhcpPool(base + 2, base + 126))),
                            "Router pool after prefix change");
                    for (var device : java.util.List.of(port, machine)) {
                        var address = device.getData(IfnAttachments.DEVICE_ADDRESS);
                        test.assertTrue(address.prefix() == 25 && address.gateway() == base + 1
                                && address.address() == leases.get(address.mac()), "Stale lease on " + device.getBlockPos());
                    }
                    test.assertTrue(port.getMainNode().getNode().getUsedChannels() == 1
                            && NetworkTopology.forward(router.wan(), port.lan(), before.mac(), before.address())
                            && NetworkTopology.forward(port.lan(), router.wan(), NetworkIdentity.mac(root), root.subnet() + 1),
                            "Switch uplink and bidirectional forwarding");
                    machine.setData(IfnAttachments.DEVICE_ADDRESS,
                            new DeviceAddress(before.address(), 25, base + 99, before.mac()));
                    test.runAfterDelay(60, () -> {
                        var renewed = machine.getData(IfnAttachments.DEVICE_ADDRESS);
                        test.assertTrue(renewed.gateway() == base + 1 && renewed.prefix() == 25
                                && renewed.address() == before.address() && renewed.mac() == before.mac()
                                && machine.getData(IfnAttachments.DHCP_LEASE), "Update gateway on an existing lease");
                        var info = com.covalent.ifn.net.NetInfoBuilder.build(level,test.absolutePos(cablePos),-1);
                        test.assertTrue(info.getBoolean("aeChannelTooltip") && info.getInt("usedChannels") > 0
                                && info.getInt("usedChannels") == cable.getUsedChannelsInfo()
                                && info.getInt("maxChannels") == cable.getMaxChannelsInfo(),"Goggles channel count " + info);
                        System.out.println("IFN_DHCP_OK prefix=25 leases=2 bidirectional=true gateway=renewed cable="
                                + info.getInt("usedChannels") + "/" + info.getInt("maxChannels"));
                        test.succeed();
                    });
                });
            });
        });
    }
}
