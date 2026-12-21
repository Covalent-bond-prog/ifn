package com.covalent.ifn.loom;

import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.net.DeviceAddress;

import net.minecraft.nbt.CompoundTag;

import java.io.IOException;
import java.util.*;

public final class ScriptNetworkConfig {
    private final Map<String, String> allow = new TreeMap<>(),
            tunnels = new TreeMap<>(),
            routes = new TreeMap<>();

    public record Endpoint(int address, String service, int version) {}

    static String name(String s) throws IOException {
        if (!s.matches("[A-Za-z_][A-Za-z_0-9.-]{0,39}")) throw new IOException("E_SERVICE_NAME");
        return s;
    }

    static int version(String n) throws IOException {
        try {
            int v = Integer.parseInt(n);
            if (v > 0 && v < 65536) return v;
        } catch (NumberFormatException ignore) {
        }
        throw new IOException("E_SERVICE_VERSION");
    }

    public boolean allows(UUID from, String service, int v, String method) {
        return allow.containsKey(from + " " + service + " " + v + " " + method);
    }

    public Endpoint tunnel(String alias, LoomMachine machine) throws IOException {
        String line = tunnels.get(alias);
        if (line == null) throw new IOException("E_NO_TUNNEL");
        String[] t = line.split(" ");
        return new Endpoint(com.covalent.ifn.block.DnsServerBlockEntity.resolve(machine.mainGrid(),t[0]), t[1], version(t[2]));
    }

    private static String tunnelHost(String host) throws IOException {
        if (host.matches("[0-9.]+")) return DeviceAddress.text(LoomPing.ipv4(host));
        if (host.equalsIgnoreCase("localhost")) return "localhost";
        try { return com.covalent.ifn.net.DnsZone.name(host); }
        catch (IllegalArgumentException e) { throw new IOException(e.getMessage()); }
    }

    public Integer gateway(int ip) throws IOException {
        String dest = routes.get(DeviceAddress.text(ip));
        return dest == null ? null : LoomPing.ipv4(dest);
    }

    public String configure(String cmd, String arg, LoomMachine machine, boolean admin)
            throws IOException {
        Map<String, String> table =
                switch (cmd) {
                    case "firewall" -> allow;
                    case "route" -> routes;
                    case "tunnel" -> tunnels;
                    default -> throw new IOException("E_COMMAND");
                };
        if (arg.isBlank() || arg.equalsIgnoreCase("list"))
            return "factory "
                    + machine.panel().machine()
                    + "\n"
                    + (table.isEmpty()
                            ? ""
                            : String.join(
                                    "\n",
                                    table.entrySet().stream()
                                            .map(e -> (e.getKey() + " " + e.getValue()).strip())
                                            .toList()));
        if (!admin) throw new IOException("E_PERM");
        String[] a = arg.split("\\s+");
        String op = a[0].toLowerCase(Locale.ROOT), key, value = "";
        boolean remove = op.equals("del") || op.equals("deny");
        switch (cmd) {
            case "firewall" -> {
                if (a.length != 5 || !Set.of("allow", "deny").contains(op))
                    throw new IOException(
                            "firewall allow|deny <factory-UUID> <service> <version> <method>");
                UUID id;
                try {
                    id = UUID.fromString(a[1]);
                } catch (IllegalArgumentException e) {
                    throw new IOException("E_FACTORY_ID");
                }
                key = id + " " + name(a[2]) + " " + version(a[3]) + " " + name(a[4]);
            }
            case "tunnel" -> {
                if (!(op.equals("add") && a.length == 5 || op.equals("del") && a.length == 2))
                    throw new IOException(
                            "tunnel add <alias> <router-IP> <service> <version> | tunnel del"
                                    + " <alias>");
                key = name(a[1]);
                if (!remove)
                    value =
                            tunnelHost(a[2])
                                    + " "
                                    + name(a[3])
                                    + " "
                                    + version(a[4]);
            }
            default -> {
                if (!(op.equals("add") && a.length == 3 || op.equals("del") && a.length == 2))
                    throw new IOException("route add <dest-IP> <gateway-IP> | route del <dest-IP>");
                key = DeviceAddress.text(LoomPing.ipv4(a[1]));
                if (!remove) value = DeviceAddress.text(LoomPing.ipv4(a[2]));
            }
        }
        if (remove) table.remove(key);
        else {
            if (table.size() >= 64 && !table.containsKey(key))
                throw new IOException("E_TABLE_FULL");
            table.put(key, value);
        }
        machine.router().setChanged();
        return "OK " + cmd + " " + key;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        write(tag, "allow", allow);
        write(tag, "tunnels", tunnels);
        write(tag, "routes", routes);
        return tag;
    }

    private void write(CompoundTag root, String key, Map<String, String> map) {
        CompoundTag t = new CompoundTag();
        map.forEach(t::putString);
        root.put(key, t);
    }

    public void load(CompoundTag tag) {
        read(tag, "allow", allow);
        read(tag, "tunnels", tunnels);
        read(tag, "routes", routes);
    }

    private void read(CompoundTag root, String key, Map<String, String> map) {
        map.clear();
        var t = root.getCompound(key);
        for (String k : t.getAllKeys()) if (map.size() < 64) map.put(k, t.getString(k));
    }

    public static FactoryRouterBlockEntity resolve(LoomMachine source, int target)
            throws IOException {
        source.router().services().require("network");
        if ((target >>> 24)==127) return source.router();
        LoomMachine hop = source;
        Set<UUID> visited = new HashSet<>();
        for (int i = 0; i < 8; i++) {
            if (!visited.add(hop.panel().machine())) throw new IOException("E_ROUTE_LOOP");
            Integer via = hop.router().scriptNetwork().gateway(target);
            int next = via == null ? target : via;
            var router = LoomLogin.find(hop.mainGrid(), next);
            router.services().require("network");
            if (via == null || next == target) return router;
            hop = LoomMachine.at(router);
        }
        throw new IOException("E_HOP_LIMIT");
    }
}
