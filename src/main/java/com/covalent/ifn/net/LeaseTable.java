package com.covalent.ifn.net;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class LeaseTable {
    private final Map<Long, Integer> leases = new LinkedHashMap<>();
    private final Map<Integer, Integer> claims = new java.util.HashMap<>();

    public boolean lease(long mac, int ip, int capacity) {
        Integer existing = leases.get(mac);
        if (existing != null && existing == ip) {
            return true;
        }
        if (existing == null && capacity > 0 && leases.size() >= capacity) {
            return false;
        }
        leases.put(mac, ip);
        if (existing != null) decrement(existing);
        claims.merge(ip, 1, Integer::sum);
        return true;
    }

    private void decrement(int ip) {
        claims.computeIfPresent(ip, (key, count) -> count == 1 ? null : count - 1);
    }

    public boolean occupiedByOther(long mac, int ip) {
        int own = java.util.Objects.equals(leases.get(mac), ip) ? 1 : 0;
        return claims.getOrDefault(ip, 0) > own;
    }

    public void release(long mac) {
        Integer ip = leases.remove(mac);
        if (ip != null) decrement(ip);
    }

    public Integer ipOf(long mac) {
        return leases.get(mac);
    }

    public boolean isConflicted(int ip) {
        return claims.getOrDefault(ip, 0) > 1;
    }

    public int size() {
        return leases.size();
    }

    public void clear() {
        leases.clear();
        claims.clear();
    }

    public Map<Long, Integer> snapshot() {
        return Map.copyOf(leases);
    }

    public void retain(Set<Long> present) {
        var iterator = leases.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            if (!present.contains(entry.getKey())) {
                decrement(entry.getValue());
                iterator.remove();
            }
        }
    }

    public int nextFree(int base, int prefix) {
        var subnet = new Ipv4Subnet(base, prefix);
        var used = new HashSet<>(leases.values());
        for (long ip = Integer.toUnsignedLong(base) + 2; ip < Integer.toUnsignedLong(subnet.broadcast()); ip++) {
            if (subnet.assignable((int)ip) && !used.contains((int)ip)) return (int)ip;
        }
        return 0;
    }

    public void save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<Long, Integer> entry : leases.entrySet()) {
            CompoundTag one = new CompoundTag();
            one.putLong("mac", entry.getKey());
            one.putInt("ip", entry.getValue());
            list.add(one);
        }
        tag.put("leases", list);
    }

    public void load(CompoundTag tag) {
        leases.clear();
        claims.clear();
        ListTag list = tag.getList("leases", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag one = list.getCompound(i);
            leases.put(one.getLong("mac"), one.getInt("ip"));
        }
        for (int ip : leases.values()) claims.merge(ip, 1, Integer::sum);
    }
}
