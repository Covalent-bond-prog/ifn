package com.covalent.ifn.loom;

import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import com.covalent.ifn.loom.k0.ProcessFiles;
import com.covalent.ifn.loom.mpm.MpmCatalog.Export;
import java.io.IOException;
import java.math.BigInteger;
import com.covalent.ifn.loom.k0.WideInteger;
import java.util.*;
import net.minecraft.resources.ResourceLocation;

public final class FactoryCalls {
    private FactoryCalls() {}
    private interface Operation { Object call(List<String> args) throws IOException; }
    private static long positive(String text) throws IOException {
        try {
            long n = Long.parseLong(text);
            if (n > 0) return n;
        } catch (NumberFormatException ignored) {}
        throw new IOException("E_RANGE");
    }
    static BigInteger quantity(String text) throws IOException {
        var value = WideInteger.parse(text);
        if (value.signum() <= 0) throw new IOException("E_RANGE");
        return value;
    }
    static long portion(BigInteger remaining) { return remaining.min(BigInteger.valueOf(Long.MAX_VALUE)).longValueExact(); }
    private static long timeout(String value) throws IOException {
        long ticks = positive(value);
        if (ticks > 72000) throw new IOException("E_TIMEOUT_RANGE");
        return ticks;
    }
    private static void add(Map<String, Export> result, ScriptJobs.Job job, LoomMachine host, String key,
                            int arity, int cost, boolean root, Operation op) {
        result.put("std/" + key, new Export(key, key, arity, cost, root, false, (ignored, args) -> {
            if (job.finished || job.stopped || host.router().isRemoved() || !host.router().getLevel().getServer().isSameThread())
                throw new IOException("E_FACTORY_OFFLINE");
            host.status().requireReady();
            if (!job.machine.equals(host.panel().machine()) || !job.disk.equals(host.status().disk())) throw new IOException("E_FACTORY_CHANGED");
            if (root && !job.root(host)) throw new IOException("E_PERM");
            if (args.size() != arity) throw new IOException("E_ARITY");
            return LoomScript.display(op.call(args));
        }));
    }

    public static Map<String, Export> bind(LoomMachine host, ScriptJobs.Job job, ProcessFiles files) {
        var result = new TreeMap<String, Export>();
        var router = host.router();
        var ports = new FactoryPorts(host, job);
        add(result,job,host,"industrial.call",3,32,true,a ->
                com.covalent.ifn.workshop.ServiceNode.command(host,a.get(0),a.get(1),a.get(2)));
        var workshops = router.loom().workshops();
        add(result,job,host,"solver.next",0,8,true,a -> workshops.next(job.pid()));
        add(result,job,host,"solver.read",2,4,true,a -> workshops.read(job.pid(),a.getFirst(),a.getLast()));
        add(result,job,host,"solver.commit",2,32,true,a -> workshops.commit(job.pid(),a.getFirst(),a.getLast()));
        add(result,job,host,"env.get",1,4,false,a -> new MpmEnvironment(host).get(a.getFirst()));
        add(result,job,host,"time.deadline",1,4,false,a -> router.getLevel().getGameTime() + timeout(a.getFirst()));
        add(result,job,host,"time.check",1,4,false,a -> {
            if (router.getLevel().getGameTime() >= positive(a.getFirst())) throw new IOException("E_TIMEOUT");
            return "";
        });
        var builtins = new LoomBuiltins(job.capacity);
        for (String name : List.of("math.min", "math.max", "math.abs", "time.date", "item.classOf", "item.tags", "resource.kind", "log.tail")) {
            int count = name.equals("time.date") ? 0 : name.equals("math.min") || name.equals("math.max") ? 2 : 1;
            int cost = new LoomBuiltins.Call(name,Collections.nCopies(count, "")).cost();
            add(result,job,host,name,count,cost,false, args -> {
                if (name.equals("log.tail")) return job.tail(Integer.parseInt(args.getFirst()));
                return builtins.execute(new LoomBuiltins.Call(name,args), (net.minecraft.server.level.ServerLevel)router.getLevel());
            });
        }
        var operations = new Operations(host, job, ports);
        add(result,job,host,"io.move",4,8,true,operations::prepare);
        add(result,job,host,"io.craft",2,8,true,operations::prepare);
        for (String op : List.of("put", "take"))
            add(result,job,host,"io." + op,4,8,true,a -> operations.sequence(a, op));
        add(result,job,host,"io.poll",1,16,true,a -> operations.poll(a.getFirst()));
        add(result,job,host,"time.tick",0,4,false,a -> router.getLevel().getGameTime());
        add(result,job,host,"time.day",0,4,false,a -> Math.floorDiv(router.getLevel().getDayTime(),24000L));
        add(result,job,host,"fs.read",1,4,false,a -> {
            var content = files.read(a.getFirst());
            if (content == null) throw new IOException("E_NOENT");
            return content;
        });
        add(result,job,host,"fs.exists",1,4,false,a -> files.exists(a.getFirst()));
        add(result,job,host,"fs.list",1,8,false,a -> files.list(a.getFirst()));
        add(result,job,host,"fs.entries",1,8,false,a -> files.entries(a.getFirst()));
        add(result,job,host,"fs.isDir",1,4,false,a -> files.directory(a.getFirst()));
        add(result,job,host,"fs.size",1,4,false,a -> {
            var content = files.read(a.getFirst());
            if (content == null) throw new IOException("E_NOENT");
            return content.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        });
        add(result,job,host,"fs.mkdir",1,16,true,a -> { files.mkdir(a.getFirst()); return "OK"; });
        add(result,job,host,"fs.remove",1,16,true,a -> { files.remove(a.getFirst()); return "OK"; });
        add(result,job,host,"fs.copy",2,32,true,a -> { files.transfer(a.getFirst(), a.getLast(), false); return "OK"; });
        add(result,job,host,"fs.move",2,32,true,a -> { files.transfer(a.getFirst(), a.getLast(), true); return "OK"; });
        add(result,job,host,"fs.write",2,16,true,a -> {
            LoomVolume.requireTextTarget(a.getFirst());
            files.save(a.getFirst(), a.get(1));
            return "OK";
        });
        add(result,job,host,"process.pid",0,4,false,a -> job.pid());
        add(result,job,host,"process.argc",0,4,false,a -> job.argc());
        add(result,job,host,"process.argv",1,4,false,a -> job.argv(a.getFirst()));
        add(result,job,host,"process.cwd",0,4,false,a -> job.cwd());
        add(result,job,host,"process.stdin",0,4,false,a -> job.stdin());
        add(result,job,host,"process.write",1,4,false,a -> { LoomEncoding.require(a.getFirst()); job.write(a.getFirst()); return ""; });
        add(result,job,host,"process.resolve",1,4,false,a -> LoomVolume.resolve(job.cwd(), a.getFirst()));
        add(result,job,host,"process.list",0,8,false,a -> ScriptJobs.status(host,"",false,job.owner,job.root(host)));
        add(result,job,host,"process.send",2,4,false,a -> {
            long pid = positive(a.getFirst());
            if (pid > Integer.MAX_VALUE) throw new IOException("E_JOB_ID");
            return job.send((int)pid,a.get(1));
        });
        add(result,job,host,"process.receive",0,4,false,a -> job.receive());
        add(result,job,host,"process.sender",0,4,false,a -> job.sender());
        add(result,job,host,"net.listen",1,8,true,a -> router.services().listen(job,a.getFirst()));
        add(result,job,host,"net.send",3,8,false,a -> router.services().send(host,a.get(0),a.get(1),a.get(2)));
        add(result,job,host,"net.receive",0,4,false,a -> job.receive());
        add(result,job,host,"net.sender",0,4,false,a -> job.sender());
        add(result,job,host,"net.request",4,16,false,a -> router.services().request(host,a.get(0),a.get(1),a.get(2),a.get(3)));
        add(result,job,host,"device.bind",1,4,false,a -> com.covalent.ifn.net.DeviceAddress.text(ports.device(a.getFirst()).ip()));
        add(result,job,host,"device.bindAll",1,8,false,a -> ports.addresses(a.getFirst()));
        for (String op : List.of("size","empty","one","at")) {
            add(result,job,host,"device."+op,op.equals("at") ? 2 : 1,4,false,a -> {
                var snapshot = a.getFirst().lines().toList();
                if (op.equals("size")) return snapshot.size();
                if (op.equals("empty")) return snapshot.isEmpty() ? 1 : 0;
                if (op.equals("one") && snapshot.size() != 1) throw new IOException(snapshot.isEmpty() ? "E_NO_DEVICE" : "E_AMBIGUOUS");
                int index = op.equals("at") ? Integer.parseInt(a.get(1)) : 0;
                if (index < 0 || index >= snapshot.size()) throw new IOException("E_OOB");
                return snapshot.get(index);
            });
        }
        add(result,job,host,"device.ip",1,4,false,a -> a.getFirst());
        add(result,job,host,"device.cap",2,4,false,a -> job.capability(ports.device(a.get(0)).pos(),a.get(1)) ? 1 : 0);
        add(result,job,host,"device.has",3,4,false,a -> BigInteger.valueOf(stored(host,a.get(1))).compareTo(quantity(a.get(2))) >= 0 ? 1 : 0);
        for (String op : List.of("online","free","capacity","busy","done"))
            add(result,job,host,"device."+op,1,4,false,a -> ports.inspect(a.getFirst(),op));
        for (String op : List.of("side", "slot")) add(result,job,host,"device."+op,2,4,false,a -> {
            String[] fields = a.getFirst().split("/",-1);
            if (fields.length < 2 || fields.length > 3) throw new IOException("E_PORT");
            String side = op.equals("side") ? a.get(1) : fields[1];
            String slot = op.equals("slot") ? "/"+a.get(1) : fields.length == 3 ? "/"+fields[2] : "";
            String label = fields[0] + "/" + side + slot;
            ports.port(label,false);
            return label;
        });
        add(result,job,host,"device.name",1,4,false,a -> ports.device(a.getFirst()).name());
        add(result,job,host,"device.type",1,4,false,a -> ports.device(a.getFirst()).type());
        add(result,job,host,"device.count",2,4,false,a -> ports.count(a.getFirst(),FactoryPorts.item(a.get(1))));
        add(result,job,host,"ae2.count",1,4,false,a -> stored(host,a.getFirst()));
        add(result,job,host,"ae2.has",2,4,false,a -> BigInteger.valueOf(stored(host,a.getFirst())).compareTo(quantity(a.get(1))) >= 0);
        add(result,job,host,"ae2.orders",0,8,false,a -> router.loom().status());
        add(result,job,host,"ae2.craft",2,16,true,a -> {
            if (job.craft != null) throw new IOException("E_BUSY");
            job.craft = new Craft(host,a.getFirst(),quantity(a.get(1)));
            return "PLANNING";
        });
        add(result,job,host,"ae2.poll",0,8,true,a -> {
            if (job.craft == null) return "IDLE";
            try {
                String status = job.craft.poll(host);
                if (status.equals("DONE")) job.craft = null;
                return status;
            } catch (IOException | RuntimeException failure) {
                job.cancelPlan();
                throw failure;
            }
        });
        for (String op : List.of("faces","physical","available","put","take")) {
            int arity = op.equals("faces") ? 1 : (op.equals("physical") || op.equals("available")) ? 2 : 4;
            add(result,job,host,"sequence." + op,arity,8,arity == 4,a -> job.io.sequenceStep(host,
                    ports.device(a.get(0)),op,arity > 1 ? a.get(1) : "",arity == 4 ? a.get(2) : "",arity == 4 ? portion(quantity(a.get(3))) : 1));
        }
        for (String kind : List.of("item", "fluid", "chemical")) {
            add(result,job,host,"transfer." + kind,4,8,true,a -> {
                String from = a.get(0), to = a.get(1), id = a.get(2);
                long amount = portion(quantity(a.get(3)));
                if (kind.equals("item")) {
                    var item = FactoryPorts.item(id);
                    return ports.move(from, item, 0, to, item, Integer.MAX_VALUE, (int)Math.min(Integer.MAX_VALUE,amount));
                }
                return new ScriptTransfer(job,job.io.me).transfer(host,kind,ports.port(from,false),ports.port(to,true),
                        ResourceLocation.tryParse(id),amount);
            });
        }
        add(result,job,host,"transfer.energy",3,8,true,a -> {
            if (!(ports.port(a.get(0),false) instanceof ScriptJobs.Job.Port from) || from.slot()!=-1
                    || !(ports.port(a.get(1),true) instanceof ScriptJobs.Job.Port to) || to.slot()!=-1) throw new IOException("E_PORT");
            if (from.pos().equals(to.pos())) throw new IOException("E_SAME_PORT");
            return ScriptEnergy.move(router.getLevel(),from,to,portion(quantity(a.get(2))));
        });
        return result;
    }

    private static long stored(LoomMachine host, String id) throws IOException {
        var grid = host.mainGrid();
        if (grid == null) throw new IOException("E_NO_NETWORK");
        return grid.getStorageService().getCachedInventory().get(AEItemKey.of(FactoryPorts.item(id)));
    }

    private static final class Operations {
        private final LoomMachine host;
        private final ScriptJobs.Job job;
        private final FactoryPorts ports;
        private List<String> request;
        private BigInteger remaining;
        private long deadline, interval;
        private Craft craft;
        private String sequence;

        Operations(LoomMachine host, ScriptJobs.Job job, FactoryPorts ports) {
            this.host = host;
            this.job = job;
            this.ports = ports;
        }

        String prepare(List<String> args) throws IOException {
            if (request != null || args.size() == 2 && job.craft != null) throw new IOException("E_BUSY");
            remaining = quantity(args.getLast());
            request = List.copyOf(args);
            interval = 0;
            return "";
        }

        String sequence(List<String> args, String op) throws IOException {
            prepare(args);
            sequence = op;
            return "";
        }

        String poll(String ticks) throws IOException {
            if (request == null) throw new IOException("E_NO_OPERATION");
            try {
                long now = host.router().getLevel().getGameTime();
                if (interval == 0) {
                    interval = timeout(ticks);
                    deadline = now + interval;
                }
                if (request.size() == 2) {
                    if (craft == null) {
                        if (job.craft != null) throw new IOException("E_BUSY");
                        job.craft = craft = new Craft(host, request.getFirst(), remaining);
                    }
                    if (job.craft != craft) throw new IOException("E_CANCELLED");
                    craft.poll(host);
                    if (!remaining.equals(craft.remaining)) deadline = now + interval;
                    remaining = craft.remaining;
                } else if (sequence != null) {
                    long moved = job.io.sequenceStep(host, ports.device(request.getFirst()), sequence,
                            request.get(1), request.get(2), portion(remaining));
                    remaining = remaining.subtract(BigInteger.valueOf(moved));
                    if (moved > 0) deadline = now + interval;
                } else {
                    var ends = new ScriptIO.Ends(ports.port(request.get(0), false), ports.port(request.get(1), true));
                    int moved = job.io.transfer(host, ends, FactoryPorts.item(request.get(2)), portion(remaining));
                    remaining = remaining.subtract(BigInteger.valueOf(moved));
                    if (moved > 0) deadline = now + interval;
                }
                if (remaining.signum() == 0) {
                    clear();
                    return "1";
                }
                if (now >= deadline) throw new IOException("E_TIMEOUT");
                return "";
            } catch (IOException | RuntimeException e) {
                clear();
                throw e;
            }
        }

        private void clear() {
            if (craft != null && job.craft == craft) job.cancelPlan();
            craft = null;
            sequence = null;
            request = null;
        }
    }

    static long craftLimit(appeng.api.networking.IGrid grid) throws IOException {
        if (grid == null) throw new IOException("E_NO_NETWORK");
        long bytes = grid.getCraftingService().getCpus().stream().mapToLong(c -> c.getAvailableStorage()).max().orElse(0L);
        return Math.clamp(bytes/4,1L,Integer.MAX_VALUE);
    }
    static final class Craft {
        LoomPlanner plan;
        private final AEItemKey key;
        private BigInteger remaining;
        private long count, limit = Integer.MAX_VALUE;
        private ScriptIO.SubmittedCraft submitted;
        Craft(LoomMachine host, String item, BigInteger quantity) throws IOException {
            key = AEItemKey.of(FactoryPorts.item(item));
            remaining = quantity;
            begin(host);
        }
        private void begin(LoomMachine host) throws IOException {
            var grid = host.mainGrid();
            if (grid == null) throw new IOException("E_NO_NETWORK");

            if (remaining.bitLength() > 31) limit = craftLimit(grid);
            count = remaining.min(BigInteger.valueOf(limit)).longValueExact();
            submitted = null;
            plan = LoomPlanner.begin(host.router().getLevel(),host.mainGrid(),IActionSource.ofMachine(host.router()),key,count);
        }
        String poll(LoomMachine host) throws IOException {
            if (!plan.result().isDone()) return "PLANNING";
            if (submitted == null) submitted = ScriptIO.submit(host,plan,key,count);
            if (!submitted.delivered(host,plan)) return "CRAFTING";
            remaining = remaining.subtract(BigInteger.valueOf(count));
            if (remaining.signum() == 0) return "DONE";
            begin(host);
            return "PLANNING";
        }
    }
}
