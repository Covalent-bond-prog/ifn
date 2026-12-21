package com.covalent.ifn.loom.k0;

import com.covalent.ifn.loom.*;
import java.io.IOException;
import java.util.ArrayList;
import net.minecraft.world.item.Item;

final class FactorySfm implements GuestSfm.Inventory {
    private final FactoryPorts ports;
    private final ArrayList<String> labels = new ArrayList<>();
    private final ArrayList<Item> items = new ArrayList<>();

    FactorySfm(LoomMachine host, ScriptJobs.Job job) { ports = new FactoryPorts(host, job); }
    public int label(String name) {
        if (name.isBlank() || name.length() > 254) throw new IllegalArgumentException("E_LABEL");
        if (!labels.contains(name)) labels.add(name);
        return labels.indexOf(name);
    }
    public int item(String name) {
        var value = FactoryPorts.item(name);
        if (!items.contains(value)) items.add(value);
        return items.indexOf(value);
    }
    private Item filter(int index) { return index < 0 ? null : items.get(index); }
    public int count(int label, int item) {
        try { return ports.count(labels.get(label), filter(item)); }
        catch (IOException e) { throw LoomScript.fault(e.getMessage()); }
    }
    public int transfer(GuestSfm.Port from, GuestSfm.Port to, int limit, long now) {
        try {
            return ports.move(labels.get(from.label()), filter(from.item()), from.retain(),
                    labels.get(to.label()), filter(to.item()), to.retain(), limit);
        } catch (IOException e) { throw LoomScript.fault(e.getMessage()); }
    }
}
