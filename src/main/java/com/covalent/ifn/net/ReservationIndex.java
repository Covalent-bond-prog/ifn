package com.covalent.ifn.net;

import com.covalent.ifn.block.DhcpService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

public final class ReservationIndex extends SavedData {
    private final Map<Long, Set<GlobalPos>> owners = new HashMap<>();
    private static final Factory<ReservationIndex> FACTORY = new Factory<>(ReservationIndex::new, ReservationIndex::load);

    public static ReservationIndex of(ServerLevel world) {
        return world.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "ifn_reserved_devices");
    }

    public void update(ServerLevel world, BlockPos pos, List<DhcpReservation> rows) {
        var server = GlobalPos.of(world.dimension(), pos);
        var wanted = new HashSet<Long>();
        for (var row : rows) wanted.add(row.mac());
        for (var it = owners.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            if (!wanted.contains(entry.getKey()) && entry.getValue().remove(server)) setDirty();
            if (entry.getValue().isEmpty()) it.remove();
        }
        for (long mac : wanted)
            if (owners.computeIfAbsent(mac, k -> new HashSet<>()).add(server)) setDirty();
    }

    public List<DhcpService> servers(ServerLevel world, long mac) {
        var result = new ArrayList<DhcpService>();
        for (var pos : Set.copyOf(owners.getOrDefault(mac, Set.of()))) {
            var level = world.getServer().getLevel(pos.dimension());
            var server = level == null ? null : DhcpService.of(level.getBlockEntity(pos.pos()));
            if (server != null && server.reserves(mac))
                result.add(server);
            else {
                var entries = owners.get(mac);
                if (entries != null && entries.remove(pos)) setDirty();
                if (entries != null && entries.isEmpty()) owners.remove(mac);
            }
        }
        return result;
    }

    private static ReservationIndex load(CompoundTag tag, HolderLookup.Provider registry) {
        var result = new ReservationIndex();
        for (var entry : tag.getList("entries", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) entry;
            var dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(row.getString("dimension")));
            result.owners.computeIfAbsent(row.getLong("mac"), k -> new HashSet<>()).add(GlobalPos.of(dim, BlockPos.of(row.getLong("pos"))));
        }
        return result;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registry) {
        var entries = new ListTag();
        owners.forEach((mac, locations) -> locations.forEach(location -> {
            var row = new CompoundTag();
            row.putLong("mac", mac);
            row.putString("dimension", location.dimension().location().toString());
            row.putLong("pos", location.pos().asLong());
            entries.add(row);
        }));
        tag.put("entries", entries);
        return tag;
    }
}
