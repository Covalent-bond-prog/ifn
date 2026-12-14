package com.covalent.ifn.net;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.GridFlags;
import appeng.api.parts.IPartHost;
import appeng.me.GridNode;
import appeng.me.cluster.IAEMultiBlock;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.me.helpers.IGridConnectedBlockEntity;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.pool.PoolConnectorBlockEntity;
import com.covalent.ifn.pool.PoolControllerBlockEntity;
import com.covalent.ifn.sequence.SequenceMachine;
import net.minecraft.world.phys.Vec3;
import com.covalent.ifn.block.DhcpBlockEntity;
import com.covalent.ifn.block.RootControllerUnitBlockEntity;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.factory.FactoryBus;
import com.covalent.ifn.factory.FactoryStats;
import com.covalent.ifn.factory.RootServerDetector;
import com.covalent.ifn.registry.IfnAttachments;
import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class NetInfoBuilder {

    private static final int BLOCK = -2;
    private static final int CENTER = -1;
    private static final int FACADE = -3;

    public static int selectedPart(BlockEntity be, Vec3 hit) {
        if (!(be instanceof IPartHost host)) return BLOCK;
        var part = host.selectPartWorld(hit);
        if (part.facade != null) return FACADE;
        return part.side == null ? CENTER : part.side.ordinal();
    }

    public static CompoundTag build(Level level, BlockPos pos) {
        return build(level, pos, BLOCK);
    }

    public static long targetMac(Level level, BlockPos pos, Vec3 hit) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return 0;
        int part = selectedPart(be, hit);
        if (part == FACADE) return 0;
        var node = nodeOf(be, part);
        if (isCable(be, node)) return 0;
        var state = be.getBlockState();
        var formed = com.covalent.ifn.factory.FactoryPartBlock.FORMED;
        var bus = state.hasProperty(formed) && state.getValue(formed)
                ? FactoryBus.of(level, pos) : FactoryBus.atDevice(level, pos);
        boolean factory = bus != null && bus.memberAt(pos) != null;
        long mac = deviceMac(be, node, factory);
        return mac == 0 ? NetworkIdentity.existing(be) : mac;
    }

    private static boolean isCable(BlockEntity be, IGridNode node) {
        return be instanceof IPartHost && (node == null || node.getOwner() instanceof appeng.api.implementations.parts.ICablePart);
    }

    private static long deviceMac(BlockEntity be, IGridNode node, boolean factory) {
        if (!factory && node == null && !(be instanceof IInWorldGridNodeHost)) return 0;
        var identity = NetworkIdentity.owner(be, node);
        return factory ? NetworkIdentity.factoryMac(identity) : NetworkIdentity.mac(identity);
    }

    public static CompoundTag build(Level level, BlockPos pos, int part) {
        CompoundTag data = new CompoundTag();
        data.putInt("targetPart", part);
        net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof com.covalent.ifn.block.FactoryFloorBlock) {
            com.covalent.ifn.factory.FactoryFloorScan.Result scan =
                    com.covalent.ifn.factory.FactoryFloorScan.scan(level, pos);
            data.putBoolean("factory", true);
            data.putBoolean("factoryFloor", true);
            if (scan.ok()) {
                data.putInt("factorySide", scan.side());
                data.putString("factoryMin", scan.min().toShortString());
            } else {
                data.putString("factoryProblem", scan.problem());
            }
            return data;
        }
        if (state.hasProperty(com.covalent.ifn.factory.FactoryPartBlock.FORMED)) {
            data.putBoolean("factory", true);
            data.putBoolean("factoryFormed", state.getValue(com.covalent.ifn.factory.FactoryPartBlock.FORMED));
            com.covalent.ifn.block.FactoryControllerPanelBlockEntity panel =
                    com.covalent.ifn.factory.FactoryMultiblock.masterPanel(level, pos);
            if (panel != null && panel.shape() != null) {
                data.putInt("factorySide", panel.shape().floorSide());
            }
        }
        if (state.getBlock() instanceof com.covalent.ifn.block.FactoryCableBlock) {
            data.putBoolean("factoryCable", true);
            data.putInt("cableChannels", FactoryBus.CHANNELS);
            if (level.getBlockEntity(pos) instanceof com.covalent.ifn.block.FactoryCableBlockEntity cable) {
                BlockPos controller = cable.controllerPos();
                if (controller != null && (!(level.getBlockEntity(controller) instanceof
                        com.covalent.ifn.block.FactoryControllerPanelBlockEntity owner) || !owner.formed())) controller = null;
                data.putString("cableController", controller == null ? "" : controller.toShortString());
                if (controller != null
                        && level.getBlockEntity(controller)
                        instanceof com.covalent.ifn.block.FactoryControllerPanelBlockEntity panel) {
                    FactoryBus bus = panel.bus();
                    if (bus != null) {
                        data.putInt("cableChannelsUsed", bus.channelsUsed());
                        data.putInt("cableRemaining",
                                Math.max(0, FactoryBus.CHANNELS - bus.channelsUsed()));
                    }
                }
            }
            return data;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            return data;
        }
        if (part == FACADE && be instanceof IPartHost) return data;
        if (data.getBoolean("factory") && !data.getBoolean("factoryFormed") && !(be instanceof FactoryRouterBlockEntity))
            return data;
        IGridNode node = nodeOf(be, part);
        var grid = node == null ? null : node.getGrid();
        boolean cable = isCable(be, node);
        if (cable) {
            data.putBoolean("plainCable", true);
            data.putBoolean("aeChannelTooltip", be instanceof IPartHost host
                    && host.getPart(null) instanceof appeng.parts.networking.IUsedChannelProvider);
        }

        if (be instanceof PoolControllerBlockEntity pool) {
            data.putBoolean("poolController", true);
            data.putInt("poolConnectors", pool.boundConnectorCount());
            data.putInt("poolConnected", pool.connectedCount());
            int budget = 0, occupiedSlots = 0, demand = 0;
            var countedLans = new java.util.HashSet<IGrid>();
            for (var member : pool.loadedConnectors()) {
                if (!member.onlineInPool()) continue;
                budget += member.poolBudget();
                if (!countedLans.add(member.subnet())) continue;
                var admission = member.admission();
                occupiedSlots += admission.occupied();
                demand = (int) Math.min(Integer.MAX_VALUE, (long) demand + admission.demand());
            }
            data.putInt("poolBudget", budget);
            data.putInt("poolOccupied", occupiedSlots);
            data.putInt("poolDemand", demand);
            int occupied = 0;
            for (int i = 0; i < PoolControllerBlockEntity.SLOT_COUNT; i++) {
                if (!pool.getLinkCard(i).isEmpty()) occupied++;
            }
            data.putInt("poolSlotsFilled", occupied);
            data.putString("poolReason", pool.statusKey());
        }

        PoolConnectorBlockEntity connector = null;
        if (be instanceof PoolConnectorBlockEntity self) {
            connector = self;
            data.putBoolean("poolConnector", true);
        } else if (!cable && grid != null && !(be instanceof PoolControllerBlockEntity)) {
            for (var candidate : grid.getMachines(PoolConnectorBlockEntity.class)) {
                if (candidate.subnet() == grid && candidate.getMainNode().getGrid() != grid) {
                    connector = candidate;
                    if (candidate.onlineInPool()) break;
                }
            }
        }

        var entry = clusterEntry(be, data);
        if (entry != null && entry.getGrid() != grid) entry = null;
        if (entry != null) {
            var core = ChannelGate.blockEntityOf(entry.getOwner());
            if (core != null) {
                data.putString("clusterPos", core.getBlockPos().toShortString());
                var address = core.getData(IfnAttachments.DEVICE_ADDRESS);
                if (address.present()) data.putString("clusterIp", address.ipText());
            }
        }

        if (connector != null) {
            boolean own = connector == be;
            boolean admitted = own ? connector.onlineInPool() : connector.admits(entry != null ? entry : node);
            var head = connector.controller();
            data.putBoolean("pooledDevice", !own);
            data.putBoolean("pooledDeviceInPool", admitted);
            int sharedBudget = connector.sharedBudget();
            data.putInt("poolBudget", sharedBudget > 0 ? sharedBudget : connector.poolBudget());
            var admission = connector.admission();
            data.putInt("poolOccupied", connector.onlineInPool() ? admission.occupied() : 0);
            data.putInt("poolDemand", admission.demand());
            data.putBoolean("poolConnectorBound", connector.controllerPos() != null);
            data.putString("poolReason", connector.statusKey());
            if (connector.controllerPos() != null) {
                var dimension = head == null ? level.dimension() : head.getLevel().dimension();
                data.putString("poolControllerPos", dimension.location() + " " + connector.controllerPos().toShortString());
            }
            if (head != null && (admitted || own)) data.putString("poolSharedIp", head.addressText());
        }

        if (data.getBoolean("factoryFormed")) FactoryStats.append(data, level, pos);
        FactoryStats.drive(data, be);
        if (be instanceof DhcpBlockEntity dhcp) {
            FactoryStats.dhcp(data, dhcp, state.getBlock() == IfnBlocks.FACTORY_DHCP.get());
        }
        if (be instanceof com.covalent.ifn.block.FactoryControllerPanelBlockEntity panel && panel.machine() != null) {
            data.putString("machine", panel.machine().toString().substring(0, 8));
        }
        if (be instanceof FactoryRouterBlockEntity) data.putBoolean("factoryRouter", true);
        if (!cable) {
            var bus = data.getBoolean("factoryFormed") ? FactoryBus.of(level, pos) : FactoryBus.atDevice(level, pos);
            appendFactory(data, bus, pos, be, node);
            long mac = deviceMac(be, node, data.getBoolean("factoryDevice"));
            if (mac != 0) data.putString("mac", DeviceAddress.macText(mac));
        }
        if (data.getBoolean("factoryDevice")) return data;

        if (node == null && !(be instanceof IInWorldGridNodeHost) && !(be instanceof AddressAuthority)) return data;
        DeviceAddress address = NetworkIdentity.owner(be, node).getData(IfnAttachments.DEVICE_ADDRESS);
        if (address.present() && !cable) {
            data.putString("ip", address.ipText());
            data.putString("gateway", DeviceAddress.text(address.gateway()));

        }
        if (be instanceof com.covalent.ifn.block.NetworkRouterBlockEntity router) {
            if (router.routing()) appendAuthority(data, router);
            data.putBoolean("routing", router.routing());
            data.putInt("lanUsed", router.downstreamChannels());
            data.putInt("lanCapacity", router.capacity() + (router.wireless() ? 2 : 0));
            if (router.wireless()) data.putInt("radius", router.radius());
        } else if (be instanceof AddressAuthority authority) appendAuthority(data, authority);
        if (be.hasData(IfnAttachments.WIRELESS) && be.getData(IfnAttachments.WIRELESS))
            data.putBoolean("wirelessConnected", WirelessLinks.connected(be));
        if (node == null || grid == null) {
            if (!data.contains("deviceState") && !cable && be instanceof IInWorldGridNodeHost)
                data.putString("deviceState", DeviceStatus.OFFLINE.key());
            return data;
        }
        data.putBoolean("node", true);
        data.putBoolean("powered", node.isPowered());
        data.putBoolean("needsChannel", node.hasFlag(GridFlags.REQUIRE_CHANNEL));
        data.putBoolean("channel", node.meetsChannelRequirements());
        data.putInt("usedChannels", node.getUsedChannels());
        data.putInt("maxChannels", node.getMaxChannels());
        var authorities = ChannelGate.authorities(grid);
        data.putInt("authorities", authorities.size());
        RootControllerUnitBlockEntity root = RootServerDetector.findRoot(grid);
        if (root != null) {
            data.putLong("rootPos", root.getBlockPos().asLong());
            if (!data.contains("subnet")) data.putString("subnet", DeviceAddress.text(root.subnet()) + "/" + root.prefixLength());
        }
        if (cable || data.contains("deviceState")) return data;

        boolean controller = be instanceof appeng.blockentity.networking.ControllerBlockEntity;
        if (controller && !(be instanceof AddressAuthority)) {
            data.putBoolean("controller", true);
            if (root != null) {
                address = root.getData(IfnAttachments.DEVICE_ADDRESS);
                if (address.present()) data.putString("controllerIp", address.ipText());
                appendAuthority(data, root);
            }
        }
        if (be instanceof SequenceMachine machine && machine.kind().logical()) {
            var core = machine.controller();
            data.putBoolean("clusterFormed", core != null);
            if (core != null) {
                data.putString("clusterPos", core.getBlockPos().toShortString());
                if (core.getMainNode().getGrid() == grid) {
                    address = core.getData(IfnAttachments.DEVICE_ADDRESS);
                    if (address.present()) data.putString("clusterIp", address.ipText());
                }
            }
        }
        var effective = NetworkIdentity.owner(be, node) == be || entry == null ? node : entry;
        boolean addressingEnabled = ChannelGate.addressingEnabled(grid);
        boolean needsAddress = addressingEnabled && ChannelGate.addressEndpoint(effective);
        boolean addressed = address.present();
        boolean uplink = !data.contains("clusterFormed") || data.getBoolean("clusterFormed");
        boolean channel = effective.meetsChannelRequirements();
        ChannelGate.Deny deny = ChannelGate.Deny.NONE;
        if ((needsAddress || ChannelGate.requiresProtocol(effective)) && effective instanceof GridNode n && !controller)
            deny = ChannelGate.reason(n);
        var head = connector == null ? null : connector.controller();
        boolean sharesHead = head != null && head.getMainNode().getGrid() != null
                && head.getMainNode().getGrid() == connector.getMainNode().getGrid();
        IGrid addressGrid = sharesHead ? head.getMainNode().getGrid() : grid;
        if (sharesHead) addressingEnabled = ChannelGate.addressingEnabled(addressGrid);
        if (connector != null && (addressingEnabled || connector == be)) {
            var reason = data.getString("poolReason");
            uplink &= data.getBoolean("pooledDeviceInPool") || reason.equals("no_ip");
            addressed = !data.getString("poolSharedIp").isEmpty();
            needsAddress = true;
            if (sharesHead && head.getMainNode().getNode() instanceof GridNode n) {
                address = head.getData(IfnAttachments.DEVICE_ADDRESS);
                if (!(be instanceof FactoryRouterBlockEntity) || deny == ChannelGate.Deny.NONE)
                    deny = ChannelGate.reason(n);
            }
            if (be instanceof FactoryRouterBlockEntity) addressed &= data.contains("ip");
        } else if (be instanceof PoolControllerBlockEntity) {
            uplink &= NetworkTopology.connected(grid);
        }
        data.putBoolean("addressingEnabled", addressingEnabled);
        int owners = addressingEnabled && address.present() ? ChannelGate.addressOwners(addressGrid, address.address()) : 0;
        boolean conflict = owners > 1;
        if (addressingEnabled && address.present() && !conflict) {
            int ip = address.address();
            var relevant = addressGrid == grid ? authorities : ChannelGate.authorities(addressGrid);
            conflict = relevant.stream().anyMatch(a -> a.leases().isConflicted(ip));
        }
        if (owners > 1) data.putInt("dups", owners);
        if (deny != ChannelGate.Deny.NONE) data.putString("deny", deny.name().toLowerCase(java.util.Locale.ROOT));
        data.putString("deviceState", DeviceStatus.of(node.isPowered() && effective.isPowered(), uplink,
                needsAddress, addressed, channel, conflict, deny).key());
        return data;
    }

    private static void appendAuthority(CompoundTag data, AddressAuthority authority) {
        data.putBoolean("authority", true);
        data.putString("subnet", DeviceAddress.text(authority.subnet()) + "/" + authority.prefixLength());
        data.putInt("leases", authority.leases().size());

    }

    private static void appendFactory(CompoundTag data, FactoryBus bus, BlockPos pos, BlockEntity be, IGridNode node) {
        var member = bus == null ? null : bus.memberAt(pos);
        if (member == null) return;
        data.putBoolean("factoryDevice", true);
        data.putBoolean("factoryNeedsAddress", member.needsAddress());
        data.putString("factoryAddr", member.address() == 0 ? "" : DeviceAddress.text(member.address()));
        data.putString("factoryRole", member.role().name().toLowerCase(java.util.Locale.ROOT));
        data.putInt("factoryChannels", member.channels());
        var status = DeviceStatus.of(bus.stateOf(pos));
        if (member.role() == FactoryBus.Role.DEVICE && node != null && !node.isPowered()) status = DeviceStatus.OFFLINE;
        if (be instanceof SequenceMachine machine && machine.kind().logical()) {
            var core = machine.controller();
            data.putBoolean("clusterFormed", core != null);
            if (core != null) {
                data.putString("clusterPos", core.getBlockPos().toShortString());
                var anchor = bus.memberAt(core.getBlockPos());
                if (core != machine && anchor != null && anchor.address() != 0)
                    data.putString("factoryCoreAddr", DeviceAddress.text(anchor.address()));
                if (core != machine && status == DeviceStatus.ONLINE)
                    status = anchor == null ? DeviceStatus.NOT_ADDRESSABLE : DeviceStatus.of(bus.stateOf(anchor.pos()));
            } else if (status != DeviceStatus.OFFLINE) status = DeviceStatus.MISSING_UPLINK;
        }
        if (member.needsAddress() && be.hasData(IfnAttachments.FACTORY_LAN_ADDRESS))
            data.putString("factoryMac", be.getData(IfnAttachments.FACTORY_LAN_ADDRESS).macText());
        data.putString("deviceState", status.key());
    }

    public static IGridNode clusterEntry(BlockEntity be, CompoundTag data) {
        if (!(be instanceof IAEMultiBlock<?> member) || be instanceof appeng.blockentity.networking.ControllerBlockEntity) return null;
        var cluster = member.getCluster();
        boolean formed = cluster != null && !cluster.isDestroyed();
        data.putBoolean("clusterFormed", formed);
        if (!formed) return null;
        if (cluster instanceof CraftingCPUCluster cpu) return cpu.getNode();
        if (cluster instanceof appeng.me.cluster.implementations.QuantumCluster bridge && bridge.getCenter() != null)
            return bridge.getCenter().getMainNode().getNode();
        return switch (cluster.getClass().getName()) {
            case "cn.dancingsnow.neoecoae.multiblock.cluster.NEComputationCluster",
                 "net.pedroksl.advanced_ae.common.cluster.AdvCraftingCPUCluster" -> {
                try {
                    yield (IGridNode) cluster.getClass().getMethod("getNode").invoke(cluster);
                } catch (ReflectiveOperationException | ClassCastException e) {
                    yield null;
                }
            }
            default -> null;
        };
    }

    public static IGridNode nodeOf(BlockEntity be, int part) {
        if (be instanceof IPartHost host) {
            if (part == BLOCK) {
                for (var side : Direction.values()) {
                    var candidate = host.getPart(side);
                    if (candidate != null && candidate.getGridNode() != null
                            && candidate.getGridNode().hasFlag(GridFlags.REQUIRE_CHANNEL)) return candidate.getGridNode();
                }
            }
            var selected = host.getPart(part >= 0 && part < 6 ? Direction.from3DDataValue(part) : null);
            return selected == null ? null : selected.getGridNode();
        }
        if (be instanceof IGridConnectedBlockEntity host) return host.getMainNode().getNode();
        if (be instanceof IInWorldGridNodeHost host) {
            for (Direction side : Direction.values()) {
                var node = host.getGridNode(side);
                if (node != null) return node;
            }
        }
        return null;
    }

    private NetInfoBuilder() {}
}
