import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class LoomCode {
    private static final Pattern GLOBAL = Pattern.compile("@([0-9]+)");
    private static final Pattern LITERAL = Pattern.compile("~([0-9]+)");
    static final List<String> ERRORS = List.of("", "E_OOB", "E_RANGE", "E_ADDRESS", "E_NO_MEMORY", "E_DIV_ZERO", "E_ALLOC", "E_MPM");
    private final Map<String, Integer> strings = new LinkedHashMap<>();
    private final Set<String> entries = new HashSet<>();
    private int labels, buffer, size;
    final boolean development;
    boolean decimal, display, heap, errors;

    LoomCode(boolean development) { this.development = development; }

    String string(String value) {
        if (value.isEmpty()) return "0";
        return "~" + strings.computeIfAbsent(value, k -> strings.size());
    }
    String label() { return "b" + labels++; }

    final class Section {
        private final StringBuilder out = new StringBuilder();
        void boundary() { out.append('\n'); }
        void line(String s) {
            size += s.length() + 1;
            if (size > (development ? 1_000_000 : 100_000)) throw new IllegalArgumentException("E_LS image limit");
            out.append(s).append('\n');
        }
        void mark(String name) { line(name + ":"); }
        void jump(String to) { line("JAL r0," + to); }
        void runtime(String label) {
            entries.add(label);
            line("JAL r14," + label);
        }
        void move(int dst, int src) {
            if (dst != src) line("ADDI r" + dst + ",r" + src + ",0");
        }
        void constant(int reg, long value) {
            short low = (short) value;
            if (value == low) line("ADDI r" + reg + ",r0," + low);
            else {
                constant(reg, (value >> 16) + (low < 0 ? 1 : 0));
                line("ADDI r13,r0,16");
                line("SHL r" + reg + ",r" + reg + ",r13");
                if (low != 0) line("ADDI r" + reg + ",r" + reg + "," + low);
            }
        }
        void echo() {
            buffer = Machine.LINE_BYTES;
            line("""
                    ADDI r1,r0,640
                    ADDI r2,r0,119
                    SVC 2
                    ADDI r3,r0,10
                    SB r3,r1,640
                    ADDI r2,r1,1
                    ADDI r1,r0,640
                    SVC 1""");
        }
        void print(String text) {
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
            for (int start = 0; start < bytes.length;) {
                int end = Math.min(bytes.length, start + Machine.LINE_BYTES);
                while (end < bytes.length && (bytes[end] & 192) == 128) end--;
                buffer = Math.max(buffer, end - start);
                for (int i = start; i < end; i += 2) {
                    boolean pair = i + 1 < end;
                    int word = (bytes[i] & 255) | (pair ? bytes[i + 1] << 8 : 0);
                    constant(3, word);
                    line((pair ? "SH" : "SB") + " r3,r0," + (640 + i - start));
                }
                constant(1, 640);
                constant(2, end - start);
                line("SVC 1");
                start = end;
            }
        }
        @Override public String toString() { return out.toString(); }
    }

    L100Assembler.Plan link(Section main, List<Section> routines, int words) {
        Section library = new Section();
        if (errors) {
            library.mark("uncaught");
            library.move(1, 11);
            library.line("JAL r14,show");
            library.print("\n");
            library.line("SUB r1,r0,r11");
            library.line("SVC 0");
            display = true;
        }
        if (decimal) {
            buffer = Math.max(buffer, 24);
            library.line(DECIMAL);
        }
        if (display) table(library);
        if (!entries.isEmpty()) RuntimeLibrary.link(library, entries);
        int globals = 640 + ((buffer + 7) & ~7);
        int start = globals + 8 * words;
        if (start > 32760) throw new IllegalArgumentException("E_LS locals limit");
        int[] offsets = new int[strings.size()];
        Section constants = new Section();
        for (var entry : strings.entrySet()) {
            byte[] data = entry.getKey().getBytes(StandardCharsets.UTF_8);
            int p = start + 8;
            offsets[entry.getValue()] = p;
            start = (p + data.length + 8) & ~7;
            if (start > 32760) throw new IllegalArgumentException("E_LS literal limit");
            constants.constant(1, data.length);
            constants.line("SW r1,r0," + (p - 8));
            constants.constant(1, entry.getKey().length());
            constants.line("SW r1,r0," + (p - 4));
            for (int i = 0; i < data.length; i += 2) {
                constants.constant(1, (data[i] & 255) | (i + 1 < data.length ? data[i + 1] << 8 : 0));
                constants.line("SH r1,r0," + (p + i));
            }
        }
        if (!development && start > 896) throw new IllegalArgumentException("E_LS locals limit");
        StringBuilder all = new StringBuilder();
        if (development && start > 896)
            all.append("ADDI r13,r0,").append(start).append("\nSLTU r13,r15,r13\nBEQ r13,r0,entry_ok\nADDI r1,r0,-4\nSVC 0\nentry_ok:\n");
        all.append(constants);
        if (heap) all.append("ADDI r12,r0,").append(start).append('\n');
        all.append(main);
        routines.forEach(all::append);
        all.append(library);
        String source = GLOBAL.matcher(all).replaceAll(match -> Integer.toString(globals + Integer.parseInt(match.group(1))));
        source = LITERAL.matcher(source).replaceAll(match -> Integer.toString(offsets[Integer.parseInt(match.group(1))]));
        try {
            return L100Assembler.layout(source, development);
        } catch (IllegalArgumentException bad) {
            if (!bad.getMessage().endsWith("code too long")) throw bad;
            throw new IllegalArgumentException("E_LS image limit", bad);
        }
    }

    private static final class RuntimeLibrary {
        private static final List<String> SOURCE = Stream.of(LoomStrings.assembly(), LoomMemory.assembly(),
                        LoomRuntime.load("codec"), LoomCollections.assembly())
                .flatMap(String::lines).map(String::strip).filter(s -> !s.isEmpty() && !s.startsWith("//")).toList();
        private static final Map<String, Integer> LABELS = new HashMap<>();
        static {
            for (int i = 0; i < SOURCE.size(); i++) {
                String line = SOURCE.get(i);
                if (line.endsWith(":") && LABELS.put(line.substring(0, line.length() - 1), i) != null)
                    throw new IllegalStateException("Duplicate runtime label " + line);
            }
        }

        private static int target(String name) {
            Integer index = LABELS.get(name);
            if (index == null) throw new IllegalStateException("Missing runtime label " + name);
            return index;
        }

        static void link(Section destination, Set<String> entries) {
            boolean[] used = new boolean[SOURCE.size()];
            var pending = new ArrayDeque<Integer>();
            for (String name : entries) pending.add(target(name));
            while (!pending.isEmpty()) {
                int i = pending.removeFirst();
                while (i < used.length && !used[i]) {
                    used[i] = true;
                    String line = SOURCE.get(i++);
                    if (line.startsWith("JAL ") || line.startsWith("BEQ ") || line.startsWith("BNE "))
                        pending.add(target(line.substring(line.lastIndexOf(',') + 1).strip()));
                    if (line.startsWith("JALR ") || line.startsWith("JAL r0,")) break;
                }
            }
            for (int i = 0; i < used.length; i++) if (used[i]) destination.line(SOURCE.get(i));
        }
    }

    private void table(Section s) {
        s.mark("show");
        for (int i = 1; i < ERRORS.size(); i++) {
            String next = label();
            s.constant(13, i);
            s.line("BNE r1,r13," + next);
            s.print(ERRORS.get(i));
            s.line("JALR r0,r14,0");
            s.mark(next);
        }
        s.line("JALR r0,r14,0");
    }

    private static final String DECIMAL = """
            decimal:
                ADDI r3,r0,663
                ADDI r2,r0,10
                SB r2,r3,0
                JAL r0,sign
            digits:
                ADDI r3,r0,664
                ADDI r2,r0,10
            sign:
                SLT r4,r1,r0
                BNE r4,r0,digit
                SUB r1,r0,r1
            digit:
                REM r5,r1,r2
                SUB r5,r0,r5
                ADDI r5,r5,48
                ADDI r3,r3,-1
                SB r5,r3,0
                DIV r1,r1,r2
                BNE r1,r0,digit
                BEQ r4,r0,write
                ADDI r3,r3,-1
                ADDI r5,r0,45
                SB r5,r3,0
            write:
                ADDI r1,r3,0
                ADDI r2,r0,664
                SUB r2,r2,r3
                SVC 1
                JALR r0,r14,0
            """;
}
