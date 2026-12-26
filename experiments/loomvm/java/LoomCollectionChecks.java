import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

final class LoomCollectionChecks {
    private static final List<String> METHODS = List.of("vec_new", "vec_length", "vec_push", "vec_pop",
            "vec_get", "vec_set", "vec_free", "map_new", "map_length", "map_set", "map_get", "map_has",
            "map_delete", "map_free", "vm_alloc", "vm_free", "vm_writeU8", "vm_readU8", "str_decode");
    private final Cpu cpu;
    private final ByteBuffer ram;

    private LoomCollectionChecks(int bytes) {
        var asm = new StringBuilder();
        for (String method : METHODS) asm.append("JAL r14,").append(method).append("\nYIELD\n");
        cpu = new Cpu(L100Assembler.assemble(asm + LoomMemory.assembly() + LoomStrings.assembly()
                + LoomCollections.assembly()), false, bytes, 0, true);
        cpu.r[12] = cpu.base + 128;
        ram = ByteBuffer.wrap(cpu.ram).order(ByteOrder.LITTLE_ENDIAN);
    }

    static void check() {
        var test = new LoomCollectionChecks(Cpu.DEVELOPMENT_DATA);
        test.vectors();
        test.maps();
        new LoomCollectionChecks(512).lifetimes();
        new LoomCollectionChecks(512).exhaustion();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private long call(String method, long... args) { return invoke(0, method, args); }

    private long invoke(int error, String method, long... args) {
        long stack = cpu.r[15];
        int pc = METHODS.indexOf(method) * 8;
        cpu.pc = pc;
        Arrays.fill(cpu.r, 1, 10, -1);
        System.arraycopy(args, 0, cpu.r, 1, args.length);
        cpu.r[11] = -1;
        int event = Cpu.BUDGET;
        for (int i = 0; i < 1_000_000 && event == Cpu.BUDGET; i++) event = cpu.run(3);
        if (event != Cpu.YIELD || cpu.pc != pc + 8 || cpu.r[14] != pc + 4 || cpu.r[15] != stack
                || cpu.r[11] != error || error != 0 && cpu.r[1] != 0)
            throw new AssertionError(method + Arrays.toString(args) + " event " + event + " error " + cpu.r[11]);
        return cpu.r[1];
    }

    private long key(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        System.arraycopy(bytes, 0, cpu.ram, 0, bytes.length);
        return call("str_decode", cpu.base, bytes.length);
    }

    private int word(long address, int offset) { return ram.getInt((int) address - cpu.base + offset); }

    private void live(int count) {
        int actual = 0;
        for (int p = (int) cpu.r[10]; p != 0; p = word(p, 0)) if (word(p, 8) != 0) actual++;
        require(actual == count, "Expected " + count + " live blocks, got " + actual);
    }

    private void vectors() {
        long v = call("vec_new", 0);
        invoke(1, "vec_pop", v);
        invoke(1, "vec_get", v, 0);
        for (int i = 0; i < 2049; i++)
            require(call("vec_push", v, Long.MIN_VALUE + i) == i + 1, "Push length");
        live(2);
        require(call("vec_length", v) == 2049, "Vector length");
        invoke(1, "vec_set", v, -1, 15);
        invoke(1, "vec_set", v, 2049, 15);
        require(call("vec_set", v, 1000, Long.MAX_VALUE) == Long.MAX_VALUE, "Vector set");
        for (int i = 2048; i >= 0; i--) {
            long expected = i == 1000 ? Long.MAX_VALUE : Long.MIN_VALUE + i;
            require(call("vec_get", v, i) == expected && call("vec_pop", v) == expected, "Vector " + i);
        }
        call("vec_free", v);
        live(0);
    }

    private void maps() {
        long m = call("map_new", 0);
        for (String s : List.of("?", "C", "G")) call("map_set", m, key(s), s.charAt(0));
        require(call("map_delete", m, key("?")) == 1 && call("map_delete", m, key("?")) == 0
                && call("map_get", m, key("C")) == 'C' && call("map_get", m, key("G")) == 'G', "Wrap");
        call("map_free", m);
        m = call("map_new", 3);
        var keys = new long[1024];
        var names = List.of("", "\0", "Aa", "BB", "a\0b", "🧶厂");
        for (int i = 0; i < keys.length; i++) keys[i] = key(i < names.size() ? names.get(i) : "key" + i);
        var expected = new HashMap<Integer, Long>();
        var random = new Random(3241);
        for (int i = 0; i < 4096; i++) {
            int index = i < keys.length ? i : random.nextInt(keys.length);
            long k = keys[index];
            if (i < keys.length || random.nextBoolean()) {
                long value = random.nextLong();
                expected.put(index, value);
                require(call("map_set", m, k, value) == value, "Map assignment");
            } else {
                boolean present = expected.remove(index) != null;
                require(call("map_delete", m, k) == (present ? 1 : 0), "Map deletion");
            }
            require(call("map_length", m) == expected.size(), "Map length");
            if (i < names.size())
                require(call("map_get", m, key(names.get(i))) == expected.get(i), "Content equality");
        }
        for (int i = 0; i < keys.length; i++) {
            Long value = expected.get(i);
            require(call("map_has", m, keys[i]) == (value == null ? 0 : 1), "Map presence " + i);
            if (value != null) require(call("map_get", m, keys[i]) == value, "Map value " + i);
            else invoke(1, "map_get", m, keys[i]);
        }
        live(2);
        call("map_free", m);
        invoke(3, "map_get", m, 0);
        live(0);
    }

    private void lifetimes() {
        for (long capacity : new long[]{-1, Long.MAX_VALUE}) {
            invoke(2, "vec_new", capacity);
            invoke(2, "map_new", capacity);
        }
        long old = call("vec_new", 1);
        int address = (int) old, data = word(old, 8);
        invoke(3, "map_length", old);
        for (long bad : new long[]{0, -1, address, old + 1, old ^ (1L << 32)}) invoke(3, "vec_free", bad);
        for (int p : new int[]{address, data}) {
            invoke(3, "vm_free", p);
            invoke(1, "vm_writeU8", p, 2);
            invoke(1, "vm_readU8", p);
        }
        call("vec_free", old);
        invoke(3, "vec_free", old);
        long v = call("vec_new", 1);
        require((int) v == address && v != old, "Handle generation");
        call("vec_push", v, 42);
        invoke(3, "vec_set", old, 0, 7);
        invoke(3, "vec_free", old);
        require(call("vec_get", v, 0) == 42, "Stale alias");
        call("vec_free", v);
        long raw = call("vm_alloc", 16);
        invoke(3, "vec_length", v);
        call("vm_free", raw);
        live(0);
    }

    private void exhaustion() {
        long top = cpu.r[15];
        cpu.r[15] = cpu.r[12] + 64;
        invoke(4, "map_new", 1);
        live(0);
        cpu.r[15] = top;
        long v = call("vec_new", 1), m = call("map_new", 3);
        call("vec_push", v, 7);
        long a = key("a"), b = key("b"), c = key("c");
        call("map_set", m, a, 11);
        call("map_set", m, b, 22);
        call("map_set", m, c, 33);
        cpu.r[15] = cpu.r[12] + 32;
        invoke(4, "vec_push", v, 8);
        invoke(4, "map_set", m, 0, 44);
        cpu.r[15] = cpu.r[12];
        invoke(4, "vec_new", 0);
        require(call("vec_length", v) == 1 && call("vec_pop", v) == 7, "Vector growth rollback");
        require(call("map_set", m, a, 10) == 10 && call("map_get", m, a) == 10
                && call("map_get", m, b) == 22 && call("map_get", m, c) == 33
                && call("map_length", m) == 3 && call("map_has", m, 0) == 0, "Map growth rollback");
        call("map_free", m);
        call("vec_free", v);
        live(0);
    }
}
