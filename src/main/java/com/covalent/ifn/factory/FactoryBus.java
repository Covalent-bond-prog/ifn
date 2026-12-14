package com.covalent.ifn.factory;

import appeng.api.implementations.blockentities.IChestOrDrive;
import appeng.api.networking.IInWorldGridNodeHost;
import com.covalent.ifn.block.DhcpBlockEntity;
import com.covalent.ifn.block.EnergyHatchBlock;
import com.covalent.ifn.block.EnergyHatchBlockEntity;
import com.covalent.ifn.block.FactoryCableBlock;
import com.covalent.ifn.block.FactoryCableBlockEntity;
import com.covalent.ifn.block.FactoryControllerPanelBlockEntity;
import com.covalent.ifn.block.FactoryDriveBlockEntity;
import com.covalent.ifn.block.FactoryRouterBlock;
import com.covalent.ifn.block.MemorySlotBlockEntity;
import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class FactoryBus {

    public static final int CONTROLLER_CHANNELS = 1024;
    public static final int CHANNELS = CONTROLLER_CHANNELS;
    public static final int ADDRESS_POOL_START = 7;
    public static final int ADDRESS_POOL_END = 254;

    public enum Role {
        CONTROLLER,
        DRIVE,
        MEMORY,
        DHCP,
        ENERGY_IN,
        ENERGY_OUT,
        DEVICE
    }

    public enum DeviceState {
        OFFLINE,
        MISSING_CHANNEL,
        MISSING_ADDRESS,
        MISSING_UPLINK,
        UPLINK_OCCUPIED,
        ONLINE;

        public String text() {
            return net.minecraft.network.chat.Component.translatable(com.covalent.ifn.net.DeviceStatus.of(this).key()).getString();
        }
    }

    public record Member(BlockPos pos, Role role, int address, int channels, boolean needsAddress, String name) {
    }

    private final List<Member> members;
    private final java.util.Map<BlockPos, BlockPos> aliases;
    private final Set<Integer> conflicts = new HashSet<>();
    private final int routerSlots;
    private final int channelsUsed;
    private final int slotsUsed;
    private final boolean overflow;
    private final java.util.Map<BlockPos, Integer> upstreamSlots;

    private FactoryBus(List<Member> members, int routerSlots, int channelsUsed, int slotsUsed,
                       boolean overflow, java.util.Map<BlockPos, Integer> upstreamSlots, java.util.Map<BlockPos, BlockPos> aliases) {
        this.aliases = java.util.Map.copyOf(aliases);
        var seen = new HashSet<Integer>();
        for (var member : members) if (member.address() != 0 && !seen.add(member.address())) conflicts.add(member.address());
        this.members = List.copyOf(members);
        this.routerSlots = routerSlots;
        this.channelsUsed = channelsUsed;
        this.slotsUsed = slotsUsed;
        this.overflow = overflow;
        this.upstreamSlots = new java.util.HashMap<>(upstreamSlots);
    }

    public List<Member> members() {
        return members;
    }

    public int routerSlots() {
        return routerSlots;
    }

    public int channelsUsed() {
        return channelsUsed;
    }

    public int slotsUsed() {
        return slotsUsed;
    }

    public boolean overflow() {
        return overflow;
    }

    public int slotOf(BlockPos pos) {
        return upstreamSlots.getOrDefault(aliases.getOrDefault(pos, pos), 0);
    }

    public Member memberAt(BlockPos pos) {
        for (Member member : members) {
            if (member.pos().equals(aliases.getOrDefault(pos, pos))) {
                return member;
            }
        }
        return null;
    }

    public DeviceState stateOf(BlockPos pos) {
        Member member = memberAt(pos);
        if (member == null) {
            return DeviceState.OFFLINE;
        }
        if (member.role() == Role.CONTROLLER) {
            return DeviceState.ONLINE;
        }
        if (channelsUsed > CONTROLLER_CHANNELS) {
            return DeviceState.MISSING_CHANNEL;
        }
        if (member.needsAddress() && member.address() == 0) {
            return DeviceState.MISSING_ADDRESS;
        }
        if (conflicts.contains(member.address())) return DeviceState.UPLINK_OCCUPIED;
        if (member.address() != 0 && slotOf(pos) == 0) {
            return DeviceState.MISSING_UPLINK;
        }
        return DeviceState.ONLINE;
    }

    public boolean locallyAddressable(BlockPos pos) {
        return locallyAddressable(memberAt(pos));
    }

    public boolean locallyAddressable(Member member) {
        return member != null && member.address() != 0 && !conflicts.contains(member.address()) && channelsUsed <= CONTROLLER_CHANNELS;
    }

    public static FactoryBus atDevice(Level level, BlockPos pos) {
        if (level == null) {
            return null;
        }
        var direct = adjacentBus(level, pos, pos);
        if (direct != null) return direct;
        var device = level.getBlockEntity(pos);
        if (device instanceof com.covalent.ifn.sequence.SequenceMachine machine && machine.kind().logical()) {
            for (var part : machine.structure()) {
                var bus = adjacentBus(level, part, pos);
                if (bus != null) return bus;
            }
        } else if (device instanceof appeng.me.cluster.IAEMultiBlock<?> member && member.getCluster() != null
                && !member.getCluster().isDestroyed()) {
            var owner = com.covalent.ifn.net.NetworkIdentity.owner(device);
            var parts = member.getCluster().getBlockEntities();
            while (parts.hasNext()) {
                var part = parts.next();
                var bus = adjacentBus(level, part.getBlockPos(), owner.getBlockPos());
                if (bus != null && bus.memberAt(pos) != null) return bus;
            }
        }
        return null;
    }

    private static FactoryBus adjacentBus(Level level, BlockPos pos, BlockPos member) {
        for (Direction direction : Direction.values()) {
            BlockPos cablePos = pos.relative(direction);
            if (level.getBlockEntity(cablePos) instanceof FactoryCableBlockEntity cable) {
                BlockPos controller = cable.controllerPos();
                if (controller != null
                        && level.getBlockEntity(controller) instanceof FactoryControllerPanelBlockEntity panel) {
                    var bus = panel.bus();
                    if (bus != null && bus.memberAt(member) != null) return bus;
                }
            }
        }
        return null;
    }

    public FactoryBusStorage storage(Level level) {
        List<IChestOrDrive> drives = new ArrayList<>();
        for (Member member : members) {
            BlockEntity be = level.getBlockEntity(member.pos());
            if (be instanceof IChestOrDrive drive) {
                drives.add(drive);
            }
        }
        return new FactoryBusStorage(drives);
    }

    public static FactoryBus of(Level level, BlockPos anyPart) {
        if (level == null) {
            return null;
        }
        FactoryControllerPanelBlockEntity panel = FactoryMultiblock.masterPanel(level, anyPart);
        if (panel == null || panel.shape() == null) {
            return null;
        }
        return panel.bus();
    }

    public static FactoryBus of(Level level, FactoryShape shape) {
        List<Member> members = new ArrayList<>();
        boolean overflow = false;
        List<BlockPos> parts = FactoryPattern.parts(shape.origin(), shape.rotation());

        FactoryControllerPanelBlockEntity master = findMaster(level, parts);
        if (master != null) {
            members.add(new Member(master.getBlockPos(), Role.CONTROLLER,
                    FactoryNumbers.ADDRESS_CONTROLLER, 0, true,
                    master.getBlockState().getBlock().getName().getString()));
        }

        FactoryDriveBlockEntity drive = findDrive(level, parts);
        if (drive != null) {
            members.add(new Member(drive.getBlockPos(), Role.DRIVE,
                    FactoryNumbers.ADDRESS_DRIVE, 1, true,
                    drive.getBlockState().getBlock().getName().getString()));
        }

        MemorySlotBlockEntity memory = findMemory(level, parts);
        if (memory != null) {
            members.add(new Member(memory.getBlockPos(), Role.MEMORY,
                    FactoryNumbers.ADDRESS_MEMORY_SLOT, 1, true,
                    memory.getBlockState().getBlock().getName().getString()));
        }

        DhcpBlockEntity dhcp = findFactoryDhcp(level, parts);
        if (dhcp != null) {
            members.add(new Member(dhcp.getBlockPos(), Role.DHCP,
                    FactoryNumbers.ADDRESS_DHCP, 1, true,
                    dhcp.getBlockState().getBlock().getName().getString()));
        }

        EnergyHatchBlockEntity energyIn = findEnergy(level, parts, true);
        if (energyIn != null) {
            members.add(new Member(energyIn.getBlockPos(), Role.ENERGY_IN,
                    FactoryNumbers.ADDRESS_ENERGY_IN, 0, true,
                    energyIn.getBlockState().getBlock().getName().getString()));
        }

        EnergyHatchBlockEntity energyOut = findEnergy(level, parts, false);
        if (energyOut != null) {
            members.add(new Member(energyOut.getBlockPos(), Role.ENERGY_OUT,
                    FactoryNumbers.ADDRESS_ENERGY_OUT, 0, true,
                    energyOut.getBlockState().getBlock().getName().getString()));
        }

        int routerSlots = findRouterSlots(level, parts);

        Set<BlockPos> core = new HashSet<>(parts);
        Set<BlockPos> cables = new HashSet<>();
        int floorY = shape.floorMin().getY();
        int side = shape.floorSide();
        int minX = shape.floorMin().getX();
        int minZ = shape.floorMin().getZ();
        for (int y = floorY + 1; y <= floorY + 8; y++) {
            for (int x = minX; x < minX + side; x++) {
                for (int z = minZ; z < minZ + side; z++) {
                    BlockPos cablePos = new BlockPos(x, y, z);
                    if (level.getBlockState(cablePos).getBlock() instanceof FactoryCableBlock) {
                        cables.add(cablePos);
                    }
                }
            }
        }

        var connected = new HashSet<BlockPos>();
        var pending = new java.util.ArrayDeque<BlockPos>();
        for (var pos : cables) {
            boolean anchored = pos.getY() == floorY + 1 &&
                    level.getBlockState(pos.below()).getBlock() instanceof com.covalent.ifn.block.FactoryFloorBlock;
            if (!anchored) for (var face : Direction.values()) {
                if (core.contains(pos.relative(face))) { anchored = true; break; }
            }
            if (anchored) { connected.add(pos); pending.addLast(pos); }
        }
        while (!pending.isEmpty()) {
            var pos = pending.removeFirst();
            for (var face : Direction.values()) {
                var next = pos.relative(face);
                if (cables.contains(next) && connected.add(next)) pending.addLast(next);
            }
        }

        var aliases = new java.util.HashMap<BlockPos, BlockPos>();
        Set<BlockPos> externalSet = new HashSet<>();
        for (BlockPos cablePos : connected) {
            BlockState cableState = level.getBlockState(cablePos);
            for (Direction direction : Direction.values()) {
                if (!FactoryCableBlock.connected(cableState, direction)) {
                    continue;
                }
                BlockPos devicePos = cablePos.relative(direction);
                if (core.contains(devicePos) || !inside(devicePos, shape)) {
                    continue;
                }
                BlockEntity candidate = level.getBlockEntity(devicePos);
                if (candidate instanceof FactoryCableBlockEntity) {
                    continue;
                }
                if (candidate instanceof IFactoryDevice
                        || candidate instanceof IInWorldGridNodeHost
                        || candidate!=null && FactoryCableBlock.hasResourcePort(level,devicePos,direction.getOpposite())) {
                    if(candidate instanceof com.covalent.ifn.sequence.SequenceMachine seq && seq.kind().logical()) {
                        var structure=seq.structure();
                        if(!structure.isEmpty() && structure.stream().allMatch(p->inside(p,shape)))externalSet.addAll(structure);
                    } else {
                        var endpoint = com.covalent.ifn.net.NetworkIdentity.owner(candidate);
                        if (endpoint != null && inside(endpoint.getBlockPos(), shape)) {
                            boolean added = externalSet.add(endpoint.getBlockPos());
                            if (endpoint != candidate) aliases.put(devicePos, endpoint.getBlockPos());
                            if (added && candidate instanceof appeng.me.cluster.IAEMultiBlock<?> multi && multi.getCluster() != null
                                    && !multi.getCluster().isDestroyed()) {
                                var partsOfMachine = multi.getCluster().getBlockEntities();
                                while (partsOfMachine.hasNext()) {
                                    var part = partsOfMachine.next();
                                    if (part != endpoint && com.covalent.ifn.net.NetworkIdentity.owner(part) == endpoint)
                                        aliases.put(part.getBlockPos(), endpoint.getBlockPos());
                                }
                            }
                        }
                    }
                }
            }
        }
        List<BlockPos> external = new ArrayList<>(externalSet);
        external.sort((a, b) -> {
            int byY = Integer.compare(a.getY(), b.getY());
            if (byY != 0) {
                return byY;
            }
            int byX = Integer.compare(a.getX(), b.getX());
            return byX != 0 ? byX : Integer.compare(a.getZ(), b.getZ());
        });

        var endpoints = external.stream().map(level::getBlockEntity)
                .filter(java.util.Objects::nonNull)
                .filter(be -> !(be instanceof IFactoryDevice device) || device.needsFactoryAddress()).toList();
        var leases = dhcp == null ? java.util.Map.<BlockPos, Integer>of() : dhcp.factoryLeases(endpoints);
        int channelsUsed = 0;
        for (Member member : members) {
            channelsUsed += member.channels();
        }
        for (BlockPos pos : external) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be == null) {
                continue;
            }
            int channels;
            boolean needsAddress;
            String name = be.getBlockState().getBlock().getName().getString();
            if (be instanceof IFactoryDevice device) {
                channels = Math.max(0, device.factoryChannels());
                needsAddress = device.needsFactoryAddress();
                name = device.factoryDeviceName();
            } else {
                channels = 1;
                needsAddress = true;
                if(be instanceof net.minecraft.world.Nameable named && named.hasCustomName())
                    name=named.getCustomName().getString();
            }
            int address = leases.getOrDefault(pos, 0);
            if (needsAddress && address == 0 && dhcp != null) overflow = true;
            members.add(new Member(pos, Role.DEVICE, address, channels, needsAddress, name));
            channelsUsed += channels;
        }
        if (channelsUsed > CONTROLLER_CHANNELS) {
            overflow = true;
        }

        java.util.Map<BlockPos, Integer> slots = new java.util.HashMap<>();
        int used = 0;
        for (Member member : members) {
            if (member.role() != Role.CONTROLLER && member.address() != 0 && used < routerSlots) {
                slots.put(member.pos(), ++used);
            }
        }
        int slotsUsed = used;

        if (master != null) {
            var represented = new HashSet<appeng.api.networking.IGrid>();
            for (var pos : cables.stream().sorted().toList()) {
                if (level.getBlockEntity(pos) instanceof FactoryCableBlockEntity cable) {
                    boolean online = connected.contains(pos);
                    cable.setControllerPos(online ? master.getBlockPos() : null);
                    var grid = cable.getMainNode().getGrid();
                    cable.setPrimarySource(online && grid != null && represented.add(grid));
                }
            }
        }
        return new FactoryBus(members, routerSlots, channelsUsed, slotsUsed, overflow, slots, aliases);
    }

    private static FactoryControllerPanelBlockEntity findMaster(Level level, List<BlockPos> parts) {
        FactoryControllerPanelBlockEntity first = null;
        for (BlockPos pos : parts) {
            if (level.getBlockEntity(pos) instanceof FactoryControllerPanelBlockEntity panel) {
                if (panel.master()) {
                    return panel;
                }
                if (first == null) {
                    first = panel;
                }
            }
        }
        return first;
    }

    private static FactoryDriveBlockEntity findDrive(Level level, List<BlockPos> parts) {
        for (BlockPos pos : parts) {
            if (level.getBlockEntity(pos) instanceof FactoryDriveBlockEntity drive) {
                return drive;
            }
        }
        return null;
    }

    private static MemorySlotBlockEntity findMemory(Level level, List<BlockPos> parts) {
        for (BlockPos pos : parts) {
            if (level.getBlockEntity(pos) instanceof MemorySlotBlockEntity memory) {
                return memory;
            }
        }
        return null;
    }

    private static DhcpBlockEntity findFactoryDhcp(Level level, List<BlockPos> parts) {
        for (BlockPos pos : parts) {
            if (level.getBlockState(pos).getBlock() == IfnBlocks.FACTORY_DHCP.get()
                    && level.getBlockEntity(pos) instanceof DhcpBlockEntity dhcp) {
                return dhcp;
            }
        }
        return null;
    }

    private static EnergyHatchBlockEntity findEnergy(Level level, List<BlockPos> parts, boolean input) {
        for (BlockPos pos : parts) {
            if (level.getBlockState(pos).getBlock() instanceof EnergyHatchBlock hatch
                    && hatch.input() == input
                    && level.getBlockEntity(pos) instanceof EnergyHatchBlockEntity energy) {
                return energy;
            }
        }
        return null;
    }

    private static int findRouterSlots(Level level, List<BlockPos> parts) {
        for (BlockPos pos : parts) {
            if (level.getBlockState(pos).getBlock() instanceof FactoryRouterBlock router) {
                return router.slots();
            }
        }
        return 0;
    }

    private static boolean inside(BlockPos pos, FactoryShape shape) {
        int floorY = shape.floorMin().getY();
        int side = shape.floorSide();
        int minX = shape.floorMin().getX();
        int minZ = shape.floorMin().getZ();
        return pos.getY() > floorY && pos.getY() <= floorY + 8
                && pos.getX() >= minX && pos.getX() < minX + side
                && pos.getZ() >= minZ && pos.getZ() < minZ + side;
    }
}
