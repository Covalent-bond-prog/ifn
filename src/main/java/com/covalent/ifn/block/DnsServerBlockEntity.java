package com.covalent.ifn.block;

import appeng.api.networking.*;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.net.DnsZone;
import com.covalent.ifn.registry.IfnBlockEntities;
import java.io.IOException;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

public final class DnsServerBlockEntity extends AENetworkedBlockEntity {
    private DnsZone zone;
    private String config = "";

    public DnsServerBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.NETWORK_DNS.get(),pos,state);
    }
    @Override protected IManagedGridNode createMainNode() { return super.createMainNode().setFlags(GridFlags.REQUIRE_CHANNEL); }
    @Override public IGridNode getGridNode(Direction side) { return getMainNode().getNode(); }
    @Override public Set<Direction> getGridConnectableSides(appeng.api.orientation.BlockOrientation orientation) {
        return EnumSet.allOf(Direction.class);
    }

    @Override public void onReady() { super.onReady(); onGridConnectableSidesChanged(); }

    public String config() { return config; }
    public void configure(String text) {
        if (text.isEmpty()) { zone=null; config=""; setChanged(); return; }
        if (text.length() > 16000) throw new IllegalArgumentException("E_DNS_ZONE_SIZE");
        var parsed=DnsZone.parse(text);
        var grid=getMainNode().getGrid();
        if (grid!=null) for (var other:grid.getMachines(DnsServerBlockEntity.class)) {
            if (other!=this && other.zone!=null && other.zone.domain().equals(parsed.domain()))
                throw new IllegalArgumentException("E_DNS_ZONE_CONFLICT: "+parsed.domain());
        }
        zone=parsed; config=parsed.serialize(); setChanged();
    }
    public static int resolve(IGrid grid, String target) throws IOException {
        if (target.equalsIgnoreCase("localhost") || target.equalsIgnoreCase("localhost.")) return 0x7f000001;
        if (target.matches("[0-9.]+")) return com.covalent.ifn.loom.LoomPing.ipv4(target);
        if (grid==null) throw new IOException("E_NO_NETWORK");
        if (!com.covalent.ifn.factory.RootServerDetector.isRootServer(grid)) throw new IOException("E_DNS_OFFLINE");
        List<DnsZone> zones=new ArrayList<>();
        for (var server:grid.getMachines(DnsServerBlockEntity.class)) {
            var node=server.getMainNode().getNode();
            if (server.zone!=null && node!=null && node.isActive() && !ChannelGate.blocksWork(node)) zones.add(server.zone);
        }
        if (zones.isEmpty()) throw new IOException("E_DNS_OFFLINE");
        try { return DnsZone.lookup(zones,target); }
        catch (IllegalArgumentException ex) { throw new IOException(ex.getMessage(),ex); }
    }
    @Override public void saveAdditional(CompoundTag tag, HolderLookup.Provider registry) {
        super.saveAdditional(tag,registry); tag.putString("dnsZone",config);
    }
    @Override public void loadTag(CompoundTag tag, HolderLookup.Provider registry) {
        super.loadTag(tag,registry); config=tag.getString("dnsZone");
        zone=config.isBlank()?null:DnsZone.parse(config);
    }
}
