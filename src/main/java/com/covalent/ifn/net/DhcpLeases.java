package com.covalent.ifn.net;

import com.covalent.ifn.block.DhcpBlockEntity;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.factory.FactoryBus;
import com.covalent.ifn.factory.RootServerDetector;
import com.covalent.ifn.item.FactoryWirelessTerminal;
import com.covalent.ifn.pool.PoolControllerBlockEntity;
import com.covalent.ifn.registry.IfnAttachments;
import com.covalent.ifn.sequence.SequenceMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.*;

public record DhcpLeases(BlockPos server, int page, int total, List<Row> rows) implements CustomPacketPayload {
    public static final int COLUMNS = 12;
    public static final int PAGE_SIZE = COLUMNS * 6;
    public record Row(int ip, long mac, ResourceLocation item, String location, boolean reserved) {
        static final StreamCodec<RegistryFriendlyByteBuf, Row> CODEC = StreamCodec.composite(
                ByteBufCodecs.INT, Row::ip, ByteBufCodecs.VAR_LONG, Row::mac, ResourceLocation.STREAM_CODEC, Row::item,
                ByteBufCodecs.STRING_UTF8, Row::location, ByteBufCodecs.BOOL, Row::reserved, Row::new);
    }
    public static final Type<DhcpLeases> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("ifn", "dhcp_leases"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DhcpLeases> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, DhcpLeases::server, ByteBufCodecs.VAR_INT, DhcpLeases::page, ByteBufCodecs.VAR_INT,
            DhcpLeases::total, Row.CODEC.apply(ByteBufCodecs.list(PAGE_SIZE)), DhcpLeases::rows, DhcpLeases::new);

    @Override public Type<DhcpLeases> type() { return TYPE; }

    private static Row row(BlockEntity device, int ip, long mac, Map<Long,Integer> reserved) {
        BlockEntity core = device;
        if (device instanceof SequenceMachine sequence && sequence.kind().logical() && sequence.controller() != null)
            core = sequence.controller();
        else {
            var entry = NetInfoBuilder.clusterEntry(device, new net.minecraft.nbt.CompoundTag());
            if (entry != null && ChannelGate.blockEntityOf(entry.getOwner()) != null) core = ChannelGate.blockEntityOf(entry.getOwner());
        }
        String location = core.getLevel().dimension().location() + " " + core.getBlockPos().toShortString();
        return new Row(ip, mac, BuiltInRegistries.ITEM.getKey(core.getBlockState().getBlock().asItem()), location,
                Objects.equals(ip, reserved.get(mac)));
    }

    public static DhcpLeases snapshot(DhcpBlockEntity dhcp, int requested) {
        var rows = new HashMap<Long,Row>();
        var level = dhcp.getLevel();
        var reserved = dhcp.config().reservedByMac();
        if (dhcp.isFactoryModule()) {
            var bus = FactoryBus.of(level, dhcp.getBlockPos());
            if (bus != null) for (var member : bus.members()) {
                if (member.address() == 0 || member.role() != FactoryBus.Role.DEVICE) continue;
                var device = level.getBlockEntity(member.pos());
                if (device == null) continue;
                var address = device.getData(IfnAttachments.FACTORY_LAN_ADDRESS);
                if (address.present()) rows.put(address.mac(), row(device, address.address(), address.mac(), reserved));
            }
        } else {
            var grid = dhcp.getMainNode().getGrid();
            var root = grid == null ? null : RootServerDetector.findRoot(grid);
            if (root != null) {
                var leases = root.leaseSnapshot();
                java.util.function.Consumer<BlockEntity> add = be -> {
                    if (be == null || !be.hasData(IfnAttachments.DEVICE_ADDRESS)) return;
                    var addr = be.getData(IfnAttachments.DEVICE_ADDRESS);
                    if (Objects.equals(leases.get(addr.mac()), addr.address()) && !rows.containsKey(addr.mac()))
                        rows.put(addr.mac(), row(be, addr.address(), addr.mac(), reserved));
                };
                for (var node : grid.getNodes()) add.accept(ChannelGate.blockEntityOf(node.getOwner()));
                for (var head : grid.getMachines(PoolControllerBlockEntity.class))
                    for (var port : head.loadedConnectors()) if (port.onlineInPool())
                        for (var remote : port.subnet().getMachines(FactoryRouterBlockEntity.class))
                            if (port.admits(remote.getMainNode().getNode())) add.accept(remote);
                for (var player : level.getServer().getPlayerList().getPlayers()) {
                    var inv = player.getInventory();
                    for (int i = 0; i < inv.getContainerSize(); i++) {
                        var stack = inv.getItem(i);
                        if (!(stack.getItem() instanceof FactoryWirelessTerminal)) continue;
                        long mac = FactoryWirelessTerminal.mac(stack);
                        if (leases.containsKey(mac) && ((FactoryWirelessTerminal) stack.getItem()).getLinkedGrid(stack, player.level(), null) == grid) rows.put(mac, new Row(leases.get(mac), mac,
                                BuiltInRegistries.ITEM.getKey(stack.getItem()), player.level().dimension().location() + " " +
                                player.blockPosition().toShortString(), Objects.equals(leases.get(mac), reserved.get(mac))));
                    }
                }
                leases.forEach((mac, ip) -> rows.computeIfAbsent(mac, id -> new Row(ip, mac,
                        ResourceLocation.withDefaultNamespace("paper"), "", Objects.equals(ip, reserved.get(mac)))));
            }
        }
        var sorted = new ArrayList<>(rows.values());
        sorted.sort(Comparator.<Row>comparingLong(row -> Integer.toUnsignedLong(row.ip())).thenComparingLong(Row::mac));
        int page = Math.clamp(requested, 0, Math.max(0, (sorted.size()-1) / PAGE_SIZE));
        int start = page * PAGE_SIZE;
        return new DhcpLeases(dhcp.getBlockPos(), page, sorted.size(), List.copyOf(sorted.subList(start, Math.min(start + PAGE_SIZE, sorted.size()))));
    }
}
