import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

final class LoomStringChecks {
    private static final List<String> METHODS = List.of("concat", "compare", "slice", "code", "char",
            "number", "decimal", "fromCodePoint", "decode", "print");
    private final Cpu cpu;
    private final StringBuilder output = new StringBuilder();

    private LoomStringChecks() {
        var asm = new StringBuilder();
        for (String method : METHODS) asm.append("JAL r14,str_").append(method).append("\nYIELD\n");
        cpu = new Cpu(L100Assembler.assemble(asm + LoomStrings.assembly()), false, 8192, 0);
        Arrays.fill(cpu.ram, (byte) 0x55);
        cpu.r[10] = 777;
        cpu.r[12] = cpu.base + 512;
    }

    static void check() {
        var test = new LoomStringChecks();
        test.unicode();
        test.numbers();
        test.boundaries();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private long call(String method, long... args) { return invoke(0, method, args); }

    private long invoke(int error, String method, long... args) {
        int pc = METHODS.indexOf(method) * 8;
        long heap = cpu.r[12], stack = cpu.r[15];
        byte[] before = error == 0 ? null : cpu.ram.clone();
        cpu.pc = pc;
        Arrays.fill(cpu.r, 1, 10, -1);
        System.arraycopy(args, 0, cpu.r, 1, args.length);
        cpu.r[11] = -1;
        for (int i = 0; i < 100_000; i++) {
            int event = cpu.run(3);
            if (event == Cpu.BUDGET) continue;
            if (event == Cpu.SVC && cpu.detail == 1 && method.equals("print")) {
                int start = (int) cpu.r[1] - cpu.base, count = (int) cpu.r[2];
                require(count > 0 && count <= 120, "Invalid print size");
                String text = new String(cpu.ram, start, count, StandardCharsets.UTF_8);
                require(Arrays.equals(text.getBytes(StandardCharsets.UTF_8), 0, count,
                        cpu.ram, start, start + count), "Split UTF-8 scalar");
                output.append(text);
                cpu.r[1] = count;
                continue;
            }
            require(event == Cpu.YIELD && cpu.pc == pc + 8 && cpu.r[14] == pc + 4
                    && cpu.r[10] == 777 && cpu.r[15] == stack && cpu.r[11] == error,
                    method + Arrays.toString(args) + " event " + event + " error " + cpu.r[11]);
            if (error != 0) require(cpu.r[1] == 0 && heap == cpu.r[12] && Arrays.equals(before, cpu.ram),
                    method + " changed state on failure");
            return cpu.r[1];
        }
        throw new AssertionError(method + " did not return");
    }

    private long decode(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        System.arraycopy(bytes, 0, cpu.ram, 0, bytes.length);
        long p = call("decode", cpu.base, bytes.length);
        expect(p, text);
        return p;
    }

    private void expect(long p, String text) {
        if (text.isEmpty()) {
            require(p == 0, "Noncanonical empty string");
            return;
        }
        int start = Math.toIntExact(p) - cpu.base;
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        var ram = ByteBuffer.wrap(cpu.ram).order(ByteOrder.LITTLE_ENDIAN);
        require((p & 7) == 0 && ram.getInt(start - 8) == bytes.length && ram.getInt(start - 4) == text.length()
                && Arrays.equals(bytes, 0, bytes.length, cpu.ram, start, start + bytes.length), "Expected " + text);
        for (int i = start + bytes.length; i < ((start + bytes.length + 8) & ~7); i++)
            require(cpu.ram[i] == 0, "Nonzero terminator or padding");
    }

    private void unicode() {
        String text = "A中🧶é\0Z";
        long p = decode(text);
        for (int i = -1; i <= text.length(); i++) {
            boolean outside = i < 0 || i == text.length();
            require(call("code", p, i) == (outside ? -1 : text.charAt(i)), "UTF-16 index " + i);
            expect(call("char", p, i), outside || Character.isLowSurrogate(text.charAt(i))
                    ? "" : Character.toString(text.codePointAt(i)));
        }
        expect(call("slice", p, 1, -1), "中🧶é\0");
        expect(call("slice", p, 3, 5), "é");
        expect(call("slice", p, -7, 3), "A中");
        expect(call("slice", p, 4, 2), "");
        expect(call("slice", p, Long.MIN_VALUE, Long.MAX_VALUE), text);
        expect(call("slice", p, -2, Long.MIN_VALUE), "");
        expect(call("concat", p, decode("文")), text + "文");
        require(call("concat", p, 0) == p && call("concat", 0, p) == p, "Empty concatenation");
        String[] ordered = {"", "a", "a\0", "b", "é", "中", "\ud7ff", "🧶", "\ue000", "\uffff"};
        long[] pointers = Arrays.stream(ordered).mapToLong(this::decode).toArray();
        for (int i = 0; i < ordered.length; i++)
            for (int j = 0; j < ordered.length; j++)
                require(call("compare", pointers[i], pointers[j]) == Integer.compare(i, j), "UTF-16 order");
        require(call("compare", p, decode(text)) == 0 && call("code", 0, 0) == -1, "String identity");
        for (int cp : new int[]{0, 127, 128, 2047, 2048, 0xd7ff, 0xe000, 0xffff, 0x10000, 0x10ffff})
            expect(call("fromCodePoint", cp), Character.toString(cp));
        for (long cp : new long[]{-1, 0xd800, 0xdfff, 0x110000, Long.MAX_VALUE})
            invoke(2, "fromCodePoint", cp);
        for (String hex : List.of("80", "c0af", "c2", "df20", "e08080", "eda080", "f0808080",
                "f4908080", "f5808080", "61f09fa7", "ff")) {
            byte[] bad = HexFormat.of().parseHex(hex);
            System.arraycopy(bad, 0, cpu.ram, 0, bad.length);
            invoke(2, "decode", cpu.base, bad.length);
        }
    }

    private void numbers() {
        for (long value : new long[]{0, -1, 7, -10, 100, Long.MIN_VALUE, Long.MAX_VALUE}) {
            long p = call("decimal", value);
            expect(p, Long.toString(value));
            require(call("number", p) == value, "Decimal round trip " + value);
        }
        require(call("number", decode("+0042")) == 42 && call("number", decode("-0")) == 0, "Sign");
        for (String bad : List.of("", "+", "-", " 1", "1.", "1\0", "1e2", "１２", "9223372036854775808",
                "-9223372036854775809", "10000000000000000000")) invoke(2, "number", decode(bad));
    }

    private void boundaries() {
        String wide = "a".repeat(119) + "🧶" + "字".repeat(82);
        long p = decode(wide);
        call("print", 0);
        call("print", p);
        require(output.toString().equals(wide), "Unexpected print output");
        cpu.r[15] = cpu.r[12] + 16;
        invoke(4, "concat", p, p);
        invoke(4, "decimal", Long.MIN_VALUE);
        expect(call("decimal", 1234567), "1234567");
        require(cpu.r[15] == cpu.r[12], "Exact stack fit");
        invoke(4, "fromCodePoint", 65);
        invoke(4, "char", p, 0);
        expect(p, wide);
    }
}
