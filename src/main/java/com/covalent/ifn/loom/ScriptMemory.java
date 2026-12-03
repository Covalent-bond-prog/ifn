package com.covalent.ifn.loom;

import static com.covalent.ifn.loom.LoomScript.*;

import java.util.*;

final class ScriptMemory implements Obj {
    private final int size;
    private final TreeMap<Integer, byte[]> blocks = new TreeMap<>();
    private final Map<String, Integer> names = new HashMap<>();
    private final java.util.function.IntSupplier otherBytes;

    ScriptMemory(int size, java.util.function.IntSupplier otherBytes) {
        this.size = size;
        this.otherBytes = otherBytes;
    }

    int used() {
        return blocks.values().stream().mapToInt(b -> b.length).sum();
    }

    void clear() {
        blocks.clear();
        names.clear();
    }

    private int address(Object v) {
        long n = v instanceof String s ? names.getOrDefault(s, -1) : integer(v);
        check(n >= 640 && n < Integer.MAX_VALUE, "E_ADDRESS");
        return (int) n;
    }

    public Object get(String key) {
        return switch (key) {
            case "alloc" ->
                    (Native)
                            a -> {
                                check(a.size() == 1 || a.size() == 2, "E_ARITY");
                                String name = a.size() == 2 ? string(a.getFirst()) : null;
                                long n = integer(a.getLast());
                                check(
                                        n > 0 && n <= size - used() - otherBytes.getAsInt(),
                                        "E_NO_MEMORY");
                                check(name == null || !names.containsKey(name), "E_ALLOC");
                                int base = 640;
                                for (var e : blocks.entrySet()) {
                                    if (base + n <= e.getKey()) break;
                                    base = e.getKey() + e.getValue().length;
                                }
                                check(base + n <= 640 + size, "E_NO_MEMORY");
                                blocks.put(base, new byte[(int) n]);
                                if (name != null) names.put(name, base);
                                return (long) base;
                            };
            case "address" -> fn(1, a -> (long) address(string(a.getFirst())));
            case "free" ->
                    fn(
                            1,
                            a -> {
                                int n = address(a.getFirst());
                                check(blocks.remove(n) != null, "E_ADDRESS");
                                names.values().removeIf(v -> v == n);
                                return null;
                            });
            case "readU8", "writeU8" ->
                    fn(
                            key.equals("readU8") ? 1 : 2,
                            a -> {
                                int n = address(a.getFirst());
                                var b = blocks.floorEntry(n);
                                check(b != null && n - b.getKey() < b.getValue().length, "E_OOB");
                                int i = n - b.getKey();
                                if (a.size() == 2) {
                                    long v = integer(a.get(1));
                                    check(v >= 0 && v <= 255, "E_RANGE");
                                    b.getValue()[i] = (byte) v;
                                }
                                return (long) Byte.toUnsignedInt(b.getValue()[i]);
                            });
            default -> throw fault("E_METHOD " + key);
        };
    }
}
