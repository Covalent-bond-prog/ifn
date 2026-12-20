import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

final class LoomCode {
    private static final Pattern GLOBAL = Pattern.compile("@([0-9]+)");
    private final Map<String, Integer> strings = new LinkedHashMap<>();
    private int labels, buffer, size;
    boolean decimal, display, length, memory, heap, errors;

    LoomCode() {
        for (String s : List.of("", "E_OOB", "E_RANGE", "E_ADDRESS", "E_NO_MEMORY", "E_DIV_ZERO")) string(s);
    }

    int string(String value) { return strings.computeIfAbsent(value, k -> strings.size()); }
    String label() { return "b" + labels++; }

    final class Section {
        private final StringBuilder out = new StringBuilder();
        void line(String s) {
            size += s.length() + 1;
            if (size > 100_000) throw new IllegalArgumentException("E_LS image limit");
            out.append(s).append('\n');
        }
        void mark(String name) { line(name + ":"); }
        void jump(String to) { line("JAL r0," + to); }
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

    byte[] link(Section main, List<Section> routines, int words) {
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
        if (display) table(library, false);
        if (length) table(library, true);
        if (memory) library.line(LoomMemory.assembly());
        int globals = 640 + ((buffer + 7) & ~7);
        int start = globals + 8 * words;
        if (start > 896) throw new IllegalArgumentException("E_LS locals limit");
        StringBuilder all = new StringBuilder();
        if (heap) all.append("ADDI r12,r0,").append(start).append('\n');
        all.append(main);
        routines.forEach(all::append);
        all.append(library);
        String source = GLOBAL.matcher(all).replaceAll(match -> Integer.toString(globals + Integer.parseInt(match.group(1))));
        try {
            return L100Assembler.assemble(source);
        } catch (IllegalArgumentException bad) {
            if (!bad.getMessage().endsWith("code too long")) throw bad;
            throw new IllegalArgumentException("E_LS image limit", bad);
        }
    }

    private void table(Section s, boolean measure) {
        s.mark(measure ? "strlen" : "show");
        for (var entry : strings.entrySet()) {
            String next = label();
            s.constant(13, entry.getValue());
            s.line("BNE r1,r13," + next);
            if (measure) s.constant(1, entry.getKey().length());
            else s.print(entry.getKey());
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
