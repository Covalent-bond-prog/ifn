package com.covalent.ifn.loom;

import com.covalent.ifn.block.DnsServerBlockEntity;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import java.io.IOException;
import java.util.*;
import net.minecraft.nbt.CompoundTag;

public final class LoomServices {
    private static final List<String> BUILTINS = List.of("network", "storage", "sshd", "httpd", "gitd", "dfsd");
    private static final List<String> DEFAULTS = BUILTINS.subList(0, 3);
    private final FactoryRouterBlockEntity router;
    private final Set<String> enabled = new TreeSet<>(DEFAULTS), running = new HashSet<>(DEFAULTS);
    private final Map<String, Unit> units = new TreeMap<>();
    private final Map<String, Integer> pids = new HashMap<>();
    private final Map<String, String> errors = new HashMap<>();
    private final Map<String, ScriptJobs.Job> listeners = new HashMap<>();
    private record Unit(UUID machine, UUID disk, UUID owner, String path) {}
    public LoomServices(FactoryRouterBlockEntity router) { this.router = router; }

    public CompoundTag save() {
        var result = new CompoundTag();
        for (String name : BUILTINS) result.putBoolean(name, enabled.contains(name));
        var files = new CompoundTag();
        units.forEach((name, unit) -> {
            var tag = new CompoundTag();
            tag.putUUID("machine", unit.machine);
            tag.putUUID("disk", unit.disk);
            tag.putUUID("owner", unit.owner);
            tag.putString("path", unit.path);
            tag.putBoolean("enabled", enabled.contains(name));
            files.put(name, tag);
        });
        result.put("units", files);
        return result;
    }

    public void load(CompoundTag data) {
        units.clear();
        enabled.clear();
        for (String name : BUILTINS) if (data.contains(name) ? data.getBoolean(name) : DEFAULTS.contains(name)) enabled.add(name);
        var files = data.getCompound("units");
        for (String name : files.getAllKeys()) {
            var t = files.getCompound(name);
            if (units.size() >= 8 || BUILTINS.contains(name) || !t.hasUUID("machine") || !t.hasUUID("disk") || !t.hasUUID("owner")) continue;
            try {
                units.put(ScriptNetworkConfig.name(name), new Unit(t.getUUID("machine"), t.getUUID("disk"),
                        t.getUUID("owner"), scriptPath(t.getString("path"))));
                if (t.getBoolean("enabled")) enabled.add(name);
            } catch (IOException malformed) {}
        }
        offline();
    }

    private static String scriptPath(String value) throws IOException {
        String path = LoomVolume.path(value);
        if (path.startsWith("/data/") || !path.matches(".+[.](ls|exl|js|sfm)")) throw new IOException("E_PATH");
        return path;
    }

    public void offline() {
        pids.clear();
        listeners.clear();
        errors.clear();
        running.clear();
        for (String name : BUILTINS) if (enabled.contains(name)) running.add(name);
    }

    public void boot(LoomMachine host) {
        for (String name : units.keySet()) if (enabled.contains(name)) {
            try { start(host, name); }
            catch (IOException e) { errors.put(name, e.getMessage()); }
        }
    }

    public boolean active(String name) {
        return running.contains(name) && switch (name) {
            case "sshd" -> running.contains("network");
            case "httpd", "gitd", "dfsd" -> running.contains("network") && running.contains("storage");
            default -> true;
        };
    }
    public void require(String name) throws IOException {
        if (!active(name)) throw new IOException("E_SERVICE_OFFLINE " + name);
    }

    private void start(LoomMachine m, String name) throws IOException {
        if (BUILTINS.contains(name)) { running.add(name); return; }
        if (live(m, name)) return;
        var unit = units.get(name);
        if (unit == null) throw new IOException("E_NO_SERVICE");
        if (!unit.machine.equals(m.panel().machine()) || !unit.disk.equals(m.status().disk())) throw new IOException("E_FACTORY_CHANGED");
        if (!m.canWrite(unit.owner)) throw new IOException("E_PERM");
        int pid = router.kernel().submit(m, unit.path, null, unit.owner, () -> false);
        pids.put(name, pid);
        errors.remove(name);
    }

    private boolean live(LoomMachine m, String name) {
        var pid = pids.get(name);
        return pid != null && ScriptJobs.live(m, pid);
    }

    private void stop(LoomMachine m, String name, UUID user) throws IOException {
        running.remove(name);
        if (name.equals("sshd") || name.equals("network")) LoomLogin.disconnect(m.panel().machine());
        if (live(m, name)) ScriptJobs.status(m, pids.get(name).toString(), true, user, true);
        pids.remove(name);
    }

    private String describe(LoomMachine m, String name) {
        String state = active(name) ? "RUN" : running.contains(name) ? "WAIT" : live(m, name) ? "PID " + pids.get(name) : "STOP";
        return name + " " + state + (enabled.contains(name) ? " enabled" : " disabled")
                + (units.containsKey(name) ? " " + units.get(name).path : "")
                + (errors.containsKey(name) ? " " + errors.get(name) : "");
    }

    public String command(LoomMachine m, String args, UUID user, boolean admin) throws IOException {
        var parts = MpmRegistry.arguments(args);
        if (parts.isEmpty() || parts.equals(List.of("list"))) {
            var lines = new StringJoiner("\n");
            for (String name : BUILTINS) lines.add(describe(m, name));
            for (String name : units.keySet()) lines.add(describe(m, name));
            return lines.toString();
        }
        if (!admin) throw new IOException("E_PERM");
        if (parts.size() < 2 || parts.size() > 3) throw new IOException("service list|start|stop|restart|enable|disable|remove <name> [file]");
        String op = parts.getFirst(), name = ScriptNetworkConfig.name(parts.get(1));
        if (parts.size() == 3) {
            if (!op.equals("enable") || BUILTINS.contains(name) || !m.canWrite(user)) throw new IOException("E_PERM");
            if (units.size() >= 8 && !units.containsKey(name)) throw new IOException("E_SERVICE_LIMIT");
            String path = scriptPath(parts.getLast());
            if (live(m, name) && !units.get(name).path.equals(path)) throw new IOException("E_BUSY");
            var file = m.mount(path);
            if (file.volume().read(file.name()) == null) throw new IOException("E_NOENT");
            units.put(name, new Unit(m.panel().machine(), m.status().disk(), user, path));
        }
        if (!BUILTINS.contains(name) && !units.containsKey(name)) throw new IOException("E_NO_SERVICE");
        switch (op) {
            case "remove" -> {
                if (!units.containsKey(name)) throw new IOException("E_PERM");
                stop(m, name, user);
                enabled.remove(name);
                units.remove(name);
                errors.remove(name);
                router.setChanged();
                return "OK " + name;
            }
            case "start" -> start(m, name);
            case "stop" -> stop(m, name, user);
            case "restart" -> { stop(m, name, user); start(m, name); }
            case "enable", "disable" -> {
                if (op.equals("enable")) enabled.add(name); else enabled.remove(name);
                router.setChanged();
            }
            default -> throw new IOException("E_COMMAND");
        }
        return describe(m, name);
    }

    void forget(ScriptJobs.Job job) { listeners.values().removeIf(value -> value == job); }
    String listen(ScriptJobs.Job job, String name) throws IOException {
        require("network");
        ScriptNetworkConfig.name(name);
        if (listeners.size() >= 16 && !listeners.containsKey(name)) throw new IOException("E_SERVICE_LIMIT");
        var prior = listeners.get(name);
        if (prior != null && prior != job && !prior.finished && !prior.stopped) throw new IOException("E_SERVICE_IN_USE");
        listeners.put(name, job);
        return name;
    }

    private LoomMachine destination(LoomMachine local, String address, String service, String method) throws IOException {
        require("network");
        int ip = address.equalsIgnoreCase("localhost") ? 0x7f000001 : DnsServerBlockEntity.resolve(local.mainGrid(), address);
        var peer = ScriptNetworkConfig.resolve(local, ip);
        var remote = LoomMachine.at(peer);
        remote.status().requireReady();
        peer.services().require("network");
        if (peer != router && !peer.scriptNetwork().allows(local.panel().machine(), service, 1, method))
            throw new IOException("E_FIREWALL");
        return remote;
    }

    String send(LoomMachine local, String address, String name, String text) throws IOException {
        var peer = destination(local, address, ScriptNetworkConfig.name(name), "send");
        var listener = peer.router().services().listeners.get(name);
        if (listener == null || listener.finished || listener.stopped) throw new IOException("E_NO_SERVICE");
        return listener.offer(local.panel().machine().toString(), text);
    }

    public String request(LoomMachine local, String address, String service, String method, String path) throws IOException {
        var remote = destination(local, address, service, method);
        remote.router().services().require(service);
        if (service.equals("httpd") && method.equals("get")) {
            if (path.equals("/")) path = "/index.html";
            if (!path.matches("/[A-Za-z0-9_-]+[.]html")) throw new IOException("E_PATH");
            var file = remote.mount("/home" + path);
            String body = file.volume().read(file.name());
            if (body == null) throw new IOException("E_NOENT");
            return body;
        }
        if (service.equals("gitd") && List.of("log", "export").contains(method) && path.equals("/home"))
            return invoke(remote, "git." + method, List.of(path));
        if (service.equals("dfsd") && List.of("list", "read").contains(method)) {
            int slash = path.indexOf('/');
            if (method.equals("read") && slash <= 0) throw new IOException("E_PATH");
            return invoke(remote, "dfs." + method, slash < 0 ? List.of(path) : List.of(path.substring(0, slash), path.substring(slash)));
        }
        throw new IOException("E_METHOD");
    }

    private static String invoke(LoomMachine remote, String name, List<String> args) throws IOException {
        var tool = MpmRegistry.current().tools().get(name);
        if (tool == null) throw new IOException("E_NO_SERVICE");
        return LoomScript.display(MpmRegistry.invoke(tool, false, MpmRegistry.context(remote), args));
    }
}
