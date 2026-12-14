package com.covalent.ifn.block;

import appeng.api.networking.IGrid;
import appeng.me.helpers.IGridConnectedBlockEntity;
import com.covalent.ifn.net.DnsZone;
import com.covalent.ifn.net.NetworkTopology;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class DnsService {
    private final BlockEntity host;
    private DnsZone zone;
    private String config = "";

    public DnsService(BlockEntity host) { this.host = host; }
    public static DnsService of(BlockEntity host) {
        if (host instanceof DnsServerBlockEntity server) return server.dns();
        if (host instanceof RootControllerUnitBlockEntity root && root.overloaded()) return root.dns();
        throw new IllegalArgumentException("E_DNS_OFFLINE");
    }
    public static List<DnsService> servers(IGrid grid) {
        var services = new ArrayList<DnsService>();
        for (var segment : NetworkTopology.reachable(grid)) {
            for (var server : segment.getMachines(DnsServerBlockEntity.class)) services.add(server.dns());
            for (var root : segment.getMachines(RootControllerUnitBlockEntity.class))
                if (root.globalActive()) services.add(root.dns());
        }
        return services;
    }
    public appeng.api.networking.IGridNode node() {
        return ((IGridConnectedBlockEntity)host).getMainNode().getNode();
    }
    public DnsZone zone() { return zone; }
    public void save(CompoundTag tag) { tag.putString("dnsZone", config); }
    public void load(CompoundTag tag) {
        config = tag.getString("dnsZone");
        zone = config.isBlank() ? null : DnsZone.parse(config);
    }

    public String config() { return config; }
    public void configure(String text) {
        if (text.isEmpty()) { zone=null; config=""; host.setChanged(); return; }
        if (text.length() > 16000) throw new IllegalArgumentException("E_DNS_ZONE_SIZE");
        var parsed=DnsZone.parse(text);
        var grid = node() == null ? null : node().getGrid();
        if (grid!=null) for (var other:servers(grid)) {
            if (other!=this && other.zone!=null && other.zone.domain().equals(parsed.domain()))
                throw new IllegalArgumentException("E_DNS_ZONE_CONFLICT: "+parsed.domain());
        }
        zone=parsed; config=parsed.serialize(); host.setChanged();
    }
}
