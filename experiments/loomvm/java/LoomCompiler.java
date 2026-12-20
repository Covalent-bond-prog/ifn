import java.nio.charset.StandardCharsets;

final class LoomCompiler {
    private final StringBuilder assembly = new StringBuilder();
    private boolean usesDecimal;
    private int depth;

    static byte[] compile(String source) {
        return new LoomCompiler().generate(new ScriptProgram(source, false));
    }

    private byte[] generate(ScriptProgram script) {
        if (script.globals() > 17) throw new IllegalArgumentException("E_LS locals limit");
        int pc = 0;
        for (var ins : script.instructions()) {
            int index = pc++;
            line("i" + index + ":");
            int n = ins.arg();
            switch (ins.op()) {
                case PUSH -> constant(++depth, ins.value() instanceof Long l ? l : Boolean.TRUE.equals(ins.value()) ? 1 : 0);
                case LOAD -> line("LD r" + (++depth) + ",r0," + (760 + n * 8));
                case STORE -> line("SD r" + (depth--) + ",r0," + (760 + n * 8));
                case DUP -> { line("ADDI r" + (depth + 1) + ",r" + depth + ",0"); depth++; }
                case POP -> depth--;
                case NEG -> line("SUB r" + depth + ",r0,r" + depth);
                case NOT -> invert();
                case ADD, SUB, MUL, DIV, REM -> binary(ins.op().name(), false);
                case LT, GT -> binary("SLT", ins.op() == ScriptProgram.Op.GT);
                case LE, GE -> { binary("SLT", ins.op() == ScriptProgram.Op.LE); invert(); }
                case EQ, NE -> {
                    binary("XOR", false);
                    if (ins.op() == ScriptProgram.Op.EQ) invert();
                    else line("SLTU r" + depth + ",r0,r" + depth);
                }
                case JUMP -> line("JAL r0,i" + n);
                case JZ, JNZ -> line((ins.op() == ScriptProgram.Op.JZ ? "BEQ" : "BNE") + " r" + (depth--) + ",r0,i" + n);
                case YIELD -> line("YIELD");
                case PRINT_TEXT -> print((String) ins.value());
                case PRINT -> {
                    depth--;
                    if (n == 0) {
                        usesDecimal = true;
                        line("JAL r14,decimal");
                    } else {
                        line("BEQ r1,r0,false" + index);
                        print("true");
                        line("JAL r0,i" + pc);
                        line("false" + index + ":");
                        print("false");
                    }
                }
                case ECHO -> line("""
                        ADDI r1,r0,640
                        ADDI r2,r0,119
                        SVC 2
                        ADDI r3,r0,10
                        SB r3,r1,640
                        ADDI r2,r1,1
                        ADDI r1,r0,640
                        SVC 1""");
                case EXIT -> {
                    if (n == 0) line("ADDI r1,r0,0");
                    else depth--;
                    line("SVC 0");
                }
                default -> throw new AssertionError(ins.op());
            }
            if (depth < 0 || depth > 12) throw new IllegalArgumentException("E_LS expression limit");
        }
        if (usesDecimal) line(DECIMAL);
        try {
            return L100Assembler.assemble(assembly.toString());
        } catch (IllegalArgumentException tooLarge) {
            throw new IllegalArgumentException("E_LS image limit", tooLarge);
        }
    }

    private void line(String s) {
        assembly.append(s).append('\n');
        if (assembly.length() > 100_000) throw new IllegalArgumentException("E_LS image limit");
    }
    private void binary(String op, boolean swap) {
        int right = depth--, left = depth;
        line(op + " r" + left + ",r" + (swap ? right : left) + ",r" + (swap ? left : right));
    }
    private void invert() {
        line("ADDI r13,r0,1");
        line("SLTU r" + depth + ",r" + depth + ",r13");
    }
    private void constant(int reg, long value) {
        short low = (short) value;
        if (value == low) line("ADDI r" + reg + ",r0," + low);
        else {
            constant(reg, (value >> 16) + (low < 0 ? 1 : 0));
            line("ADDI r13,r0,16");
            line("SHL r" + reg + ",r" + reg + ",r13");
            if (low != 0) line("ADDI r" + reg + ",r" + reg + "," + low);
        }
    }
    private void print(String text) {
        byte[] bytes = (text + "\n").getBytes(StandardCharsets.UTF_8);
        for (int start = 0; start < bytes.length;) {
            int end = Math.min(bytes.length, start + Machine.LINE_BYTES);
            while (end < bytes.length && (bytes[end] & 192) == 128) end--;
            for (int i = start; i < end; i += 2) {
                boolean pair = i + 1 < end;
                int word = (bytes[i] & 255) | (pair ? bytes[i + 1] << 8 : 0);
                line("ADDI r3,r0," + word);
                line((pair ? "SH" : "SB") + " r3,r0," + (640 + i - start));
            }
            line("ADDI r1,r0,640");
            line("ADDI r2,r0," + (end - start));
            line("SVC 1");
            start = end;
        }
    }

    private static final String DECIMAL = """
            decimal:
                ADDI r3,r0,759
                ADDI r2,r0,10
                SB r2,r3,0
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
                ADDI r2,r0,760
                SUB r2,r2,r3
                SVC 1
                JALR r0,r14,0
            """;
}
