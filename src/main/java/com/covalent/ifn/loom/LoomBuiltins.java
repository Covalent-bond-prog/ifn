package com.covalent.ifn.loom;

import java.util.*;
import java.util.regex.Pattern;
import java.io.IOException;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;

public final class LoomBuiltins {
    public static final List<String> NAMES = List.of("math.min","math.max","math.abs","item.classOf","item.tags",
            "resource.kind","vm.alloc","vm.address","vm.free","time.tick","time.day","time.date","log.tail");
    private record Allocation(int address, int size) {}
    private final Map<String,Allocation> allocations = new HashMap<>();
    private final Deque<String> log = new ArrayDeque<>();
    private final int memory;

    public LoomBuiltins(int bytes) { memory = bytes; }

    public void log(String message) {
        if (log.size() == 32) log.removeFirst();
        log.addLast(message.length() > 256 ? message.substring(0,256) : message);
    }

    public record Call(String name, List<String> args) {
        public int cost() {
            return 4 + args.size() + switch (name) {
                case "item.tags","log.tail" -> 16;
                case "vm.alloc","vm.free","item.classOf","time.date" -> 8;
                default -> 2;
            };
        }
    }

    private static final Pattern CALL = Pattern.compile("([a-zA-Z.]+)\\((.*)\\)");
    private static final Pattern ARG = Pattern.compile("\\s*(?:\"([^\"\\\\]*)\"|(-?\\d+))\\s*(,|$)");

    public static Call parse(String text) throws IOException {
        var match = CALL.matcher(text.strip().replaceFirst(";\\s*$",""));
        if (!match.matches() || !NAMES.contains(match.group(1))) throw new IOException("E_FUNCTION");
        var args = new ArrayList<String>();
        var body = match.group(2).strip();
        var token = ARG.matcher(body);
        int offset = 0;
        while (offset < body.length()) {
            if (!token.region(offset,body.length()).lookingAt()) throw new IOException("E_ARGUMENT");
            args.add(token.group(1)==null ? token.group(2) : token.group(1));
            offset = token.end();
            if (offset==body.length() && token.group(3).equals(",")) throw new IOException("E_ARGUMENT");
        }
        return new Call(match.group(1), List.copyOf(args));
    }

    private int allocated;
    int allocatedBytes() { return allocated; }
    void clearMemory() { allocations.clear(); allocated = 0; }

    public String execute(Call call, ServerLevel level) throws IOException {
        return execute(call, level, memory);
    }

    public String execute(Call call, ServerLevel level, int freeBytes) throws IOException {
        var a = call.args();
        int expected = switch(call.name()) {
            case "time.tick","time.day","time.date" -> 0;
            case "math.min","math.max","vm.alloc" -> 2;
            default -> 1;
        };
        if (a.size()!=expected) throw new IOException("E_ARITY");
        try {
            return switch(call.name()) {
                case "math.min" -> ""+Math.min(Long.parseLong(a.get(0)),Long.parseLong(a.get(1)));
                case "math.max" -> ""+Math.max(Long.parseLong(a.get(0)),Long.parseLong(a.get(1)));
                case "math.abs" -> ""+Math.absExact(Long.parseLong(a.getFirst()));
                case "time.tick" -> ""+level.getGameTime();
                case "time.day" -> ""+Math.floorDiv(level.getDayTime(),24000L);
                case "time.date" -> java.time.LocalDate.now(java.time.Clock.systemUTC()).toString();
                case "log.tail" -> {
                    int count = Integer.parseInt(a.getFirst());
                    if (count < 0 || count > 32) throw new IOException("E_RANGE");
                    yield String.join("\n",log.stream().skip(Math.max(0,log.size()-count)).toList());
                }
                case "item.classOf","item.tags" -> {
                    var id = ResourceLocation.tryParse(a.getFirst());
                    if (id == null) throw new IOException("E_ITEM");
                    var item = BuiltInRegistries.ITEM.getOptional(id).orElseThrow(() -> new IOException("E_ITEM"));
                    if (call.name().equals("item.classOf")) yield item.getClass().getName();
                    yield String.join(" ",item.builtInRegistryHolder().tags().map(t -> t.location().toString()).sorted().toList());
                }
                case "resource.kind" -> {
                    var id = ResourceLocation.tryParse(a.getFirst());
                    if (id == null) throw new IOException("E_RESOURCE");
                    if (BuiltInRegistries.ITEM.containsKey(id)) yield LoomResources.kind(BuiltInRegistries.ITEM.get(id).getDefaultInstance());
                    if (BuiltInRegistries.FLUID.containsKey(id)) yield "fluid";
                    throw new IOException("E_RESOURCE");
                }
                case "vm.alloc" -> {
                    int size = Integer.parseInt(a.get(1));
                    if (size<=0 || a.getFirst().isEmpty() || allocations.containsKey(a.getFirst())) throw new IOException("E_ALLOC");
                    int address = com.covalent.ifn.factory.FactoryNumbers.MEMORY_BASE_USED;
                    var blocks = allocations.values().stream().sorted(Comparator.comparingInt(Allocation::address)).toList();
                    for (var block : blocks) {
                        if (size <= block.address()-address) break;
                        address = block.address()+block.size();
                    }
                    if (size > freeBytes || size > memory-address) throw new IOException("ENOMEM");
                    allocated += size;
                    allocations.put(a.getFirst(),new Allocation(address,size));
                    yield ""+address;
                }
                case "vm.address" -> {
                    var addr = allocations.get(a.getFirst());
                    if (addr==null) throw new IOException("E_ADDRESS");
                    yield ""+addr.address();
                }
                case "vm.free" -> {
                    var released = allocations.remove(a.getFirst());
                    if (released == null) throw new IOException("E_ADDRESS");
                    allocated -= released.size();
                    yield "ok";
                }
                default -> throw new IOException("E_FUNCTION");
            };
        } catch (NumberFormatException | ArithmeticException ex) { throw new IOException("E_RANGE"); }
    }
}
