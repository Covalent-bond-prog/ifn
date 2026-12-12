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
    private final Set<Integer> conflicted = new HashSet<>();

    public boolean lease(long mac, int ip, int capacity) {
        Integer existing = leases.get(mac);
        if (existing != null && existing == ip) {
            return true;
        }
        if (existing == null && capacity > 0 && leases.size() >= capacity) {
            return false;
        }
        for (Map.Entry<Long, Integer> entry : leases.entrySet()) {
            if (entry.getKey() != mac && entry.getValue() == ip) {
                conflicted.add(ip);
                return false;
            }
        }
        leases.put(mac, ip);
        conflicted.remove(ip);
        return true;
    }

    public void release(long mac) {
        Integer ip = leases.remove(mac);
        if (ip != null) {
            conflicted.remove(ip);
        }
    }

    public Integer ipOf(long mac) {
        return leases.get(mac);
    }

    public boolean isConflicted(int ip) {
        return conflicted.contains(ip);
    }

    public int size() {
        return leases.size();
    }

    public void clear() {
        leases.clear();
        conflicted.clear();
    }

    public Map<Long, Integer> snapshot() {
        return Map.copyOf(leases);
    }

    public void retain(Set<Long> present) {
        var iterator = leases.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Long, Integer> entry = iterator.next();
            if (!present.contains(entry.getKey())) {
                conflicted.remove(entry.getValue());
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
        conflicted.clear();
        ListTag list = tag.getList("leases", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag one = list.getCompound(i);
            leases.put(one.getLong("mac"), one.getInt("ip"));
        }
        Set<Integer> seen = new HashSet<>();
        for (int ip : leases.values()) {
            if (!seen.add(ip)) {
                conflicted.add(ip);
            }
        }
    }
}
