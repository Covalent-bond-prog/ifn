import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

final class L100Assembler {
    private static final Pattern LABEL = Pattern.compile("[A-Za-z_][A-Za-z_0-9]*");
    private static final Pattern REGISTER = Pattern.compile("[rR]([0-9]|1[0-5])");
    private static final Pattern NUMBER = Pattern.compile("[+-]?[0-9]+");
    private static final Pattern ASCII = Pattern.compile("'([ -~]{1,2})'");
    private static final Pattern TEXT = Pattern.compile("TEXT\\s+([0-9]{1,3}),\\s*\"([ -!#-~]+)\"");
    private static final Pattern PREPEND = Pattern.compile("PREPEND\\s+\"([ -!#-~]{1,128})\"");

    private L100Assembler() {}

    private enum Op {
        NOP(0x00, ""), ADDI(0x01, "DAS"),
        ADD(0x02, "DAB"), SUB(0x03, "DAB"), MUL(0x04, "DAB"), DIV(0x05, "DAB"),
        REM(0x06, "DAB"), SLT(0x07, "DAB"), SLTU(0x08, "DAB"), AND(0x09, "DAB"),
        OR(0x0a, "DAB"), XOR(0x0b, "DAB"), SHL(0x0c, "DAB"), SHR(0x0d, "DAB"),
        SAR(0x0e, "DAB"),
        LBU(0x10, "DAS"), LHU(0x11, "DAS"), LWU(0x12, "DAS"), LD(0x13, "DAS"),
        SB(0x14, "DAS"), SH(0x15, "DAS"), SW(0x16, "DAS"), SD(0x17, "DAS"),
        BEQ(0x20, "DAP"), BNE(0x21, "DAP"), JAL(0x22, "DP"), JALR(0x23, "DAS"),
        SVC(0x30, "N"), YIELD(0x31, ""), RUN(0x32, ""), WAIT(0x33, ""), HOST(0x34, "N");

        final int opcode;
        final String operands;

        Op(int opcode, String operands) {
            this.opcode = opcode;
            this.operands = operands;
        }
    }

    private record Instruction(int line, String text) {}

    static byte[] assemble(String source) {
        return assemble(source, false);
    }

    static byte[] assemble(String source, boolean development) {
        return layout(source, development).assemble();
    }

    static Plan layout(String source, boolean development) {
        if (source == null) throw error(1, "missing source");
        var labels = new HashMap<String, Integer>();
        var instructions = new ArrayList<Instruction>();
        var boundaries = new BitSet();
        int line = 0, pending = 0;
        for (var lines = source.lines().iterator(); lines.hasNext();) {
            String text = lines.next().strip();
            line++;
            if (text.isEmpty()) {
                boundaries.set(instructions.size());
                continue;
            }
            if (text.startsWith("//")) continue;
            if (text.endsWith(":")) {
                boundaries.set(instructions.size());
                String name = text.substring(0, text.length() - 1);
                if (!LABEL.matcher(name).matches()) throw error(line, "invalid label " + name);
                if (labels.putIfAbsent(name, instructions.size()) != null)
                    throw error(line, "duplicate label " + name);
                pending = line;
            } else {
                var literal = TEXT.matcher(text);
                var prefix = PREPEND.matcher(text);
                if (literal.matches()) {
                    int address = Integer.parseInt(literal.group(1));
                    byte[] bytes = literal.group(2).getBytes(StandardCharsets.US_ASCII);
                    if (address < 384 || (address & 1) != 0 || bytes.length > 640 - address)
                        throw error(line, "TEXT outside aligned K buffer");
                    for (int i = 0; i < bytes.length; i += 2) {
                        boolean pair = i + 1 < bytes.length;
                        int value = bytes[i] + (pair ? bytes[i + 1] << 8 : 0);
                        instructions.add(new Instruction(line, "ADDI r6,r0," + value));
                        instructions.add(new Instruction(line, (pair ? "SH" : "SB") + " r6,r0," + (address + i)));
                    }
                    instructions.add(new Instruction(line, "ADDI r4,r0," + bytes.length));
                } else if (prefix.matches()) {
                    String value = prefix.group(1);
                    instructions.add(new Instruction(line, "ADDI r3,r3,-" + value.length()));
                    for (int i = 0; i < value.length(); i++) {
                        instructions.add(new Instruction(line, "ADDI r6,r0," + (int) value.charAt(i)));
                        instructions.add(new Instruction(line, "SB r6,r3," + i));
                    }
                } else instructions.add(new Instruction(line, text));
                int limit = development ? L100Image.DEVELOPMENT_MAX_CODE : L100Image.MAX_CODE;
                if (instructions.size() > limit / 4) throw error(line, "code too long");
                pending = 0;
            }
        }
        if (pending != 0) throw error(pending, "label has no instruction");
        if (instructions.isEmpty()) throw error(1, "no instructions");
        return new Plan(instructions, labels, boundaries);
    }

    static final class Plan {
        private final ArrayList<Instruction> instructions;
        private final Map<String, Integer> labels;
        private final BitSet boundaries;

        private Plan(ArrayList<Instruction> instructions, Map<String, Integer> labels, BitSet boundaries) {
            this.instructions = instructions;
            this.labels = labels;
            this.boundaries = boundaries;
        }

        int size() { return instructions.size(); }

        byte[] assemble() {
            var code = ByteBuffer.allocate(size() * 4).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < size(); i++) code.putInt(encode(instructions.get(i), i + 1, labels));
            return code.array();
        }

        void emit(int start, int[] words) {
            int end = Math.min(size(), start + 32);
            for (int i = start; i < end && (i == start || !boundaries.get(i)); i++) {
                Instruction op = instructions.get(i);
                if (op == null) break;
                words[i] = encode(op, i + 1, labels);
                instructions.set(i, null);
            }
        }
    }

    private static int encode(Instruction instruction, int next, Map<String, Integer> labels) {
        int line = instruction.line();
        String[] parts = instruction.text().split("\\s+", 2);
        Op op;
        try {
            op = Op.valueOf(parts[0].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw error(line, "unknown instruction " + parts[0]);
        }
        String[] args = parts.length == 1 ? new String[0] : parts[1].split(",", -1);
        if (args.length != op.operands.length())
            throw error(line, op + " expects " + op.operands.length() + " operands");
        int word = op.opcode;
        for (int i = 0; i < args.length; i++) {
            String arg = args[i].strip();
            char field = op.operands.charAt(i);
            if (field == 'D' || field == 'A' || field == 'B') {
                if (!REGISTER.matcher(arg).matches()) throw error(line, "invalid register " + arg);
                int shift = field == 'D' ? 8 : field == 'A' ? 12 : 16;
                word |= Integer.parseInt(arg.substring(1)) << shift;
            } else {
                int value;
                var literal = ASCII.matcher(arg);
                if (op == Op.ADDI && literal.matches()) {
                    String bytes = literal.group(1);
                    value = bytes.charAt(0) | (bytes.length() == 2 ? bytes.charAt(1) << 8 : 0);
                } else if (field == 'P' && LABEL.matcher(arg).matches()) {
                    Integer target = labels.get(arg);
                    if (target == null) throw error(line, "undefined label " + arg);
                    value = target - next;
                } else {
                    if (!NUMBER.matcher(arg).matches()) throw error(line, "invalid number " + arg);
                    try {
                        value = Integer.parseInt(arg);
                    } catch (NumberFormatException ex) {
                        throw error(line, "operand out of range " + arg);
                    }
                }
                if (field == 'N' ? value < 0 || value > 65535 : value < -32768 || value > 32767)
                    throw error(line, "operand out of range " + arg);
                word |= value << 16;
            }
        }
        return word;
    }

    private static IllegalArgumentException error(int line, String message) {
        return new IllegalArgumentException("line " + line + ": " + message);
    }
}
