import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

final class GuestJs extends GuestInterpreter {
    static final Object UNDEFINED = new Object();
    private record Frame(Frame parent, int base, int returnPc) {}
    private final List<ScriptProgram.Ins> code;
    private final Object[] stack;
    private final int capacity;
    private int top, bytes;
    private Frame frame;
    private boolean reading;
    private String service;
    private List<String> arguments;
    private String failure;

    String failure() { return failure; }

    private int invalidText() {
        failure = "E_UTF8";
        return TYPE;
    }

    GuestMpm.Call request(GuestMpm mpm) {
        var call = mpm.interpreted(service, arguments);
        arguments = null;
        return call;
    }

    void complete(GuestDisk disk, GuestMpm.Call call) {
        try {
            if (capacity - bytes < call.reserve()) throw new java.io.IOException("E_NO_MEMORY");
            push(call.execute(disk));
        } catch (java.io.IOException error) { failure = java.util.Objects.toString(error.getMessage(), "E_MPM_CALL"); }
        service = null;
    }

    GuestJs(String source, int dataBytes) {
        var script = new ScriptProgram(source);
        capacity = Math.min(dataBytes, 4096);
        stack = new Object[capacity / 8];
        code = script.instructions();
        if (script.globals() > stack.length) throw new IllegalArgumentException("E_JS globals limit");
        for (int i = 0; i < script.globals(); i++) push(UNDEFINED);
    }

    private static int size(Object value) { return 8 + (value instanceof String s ? 2 * s.length() : 0); }
    private void set(int index, Object value) {
        bytes += size(value) - size(stack[index]);
        stack[index] = value;
    }
    private void push(Object value) {
        if (top == stack.length) { bytes = capacity + 1; return; }
        stack[top++] = value;
        bytes += size(value);
    }
    private Object pop() {
        Object value = stack[--top];
        stack[top] = null;
        bytes -= size(value);
        return value;
    }
    private int index(int slot) { return slot >= 0 ? slot : frame.base - slot - 1; }
    private static boolean truth(Object x) {
        if (x instanceof Double n) return n != 0 && !n.isNaN();
        return x != null && x != UNDEFINED && !Boolean.FALSE.equals(x) && !"".equals(x);
    }
    private static String display(Object x) {
        if (x == UNDEFINED) return "undefined";
        if (!(x instanceof Double n) || !Double.isFinite(n)) return String.valueOf(x);
        if (n == 0) return "0";
        if (Math.abs(n) >= 1e-6 && Math.abs(n) < 1e21) return BigDecimal.valueOf(n).stripTrailingZeros().toPlainString();
        return n.toString().replace(".0E", "E").replace("E-", "e-").replace("E", "e+");
    }
    private static double number(Object value) {
        if (value == null) return 0;
        if (value instanceof Double d) return d;
        if (value instanceof Boolean b) return b ? 1 : 0;
        if (value instanceof String s) {
            if (s.isBlank()) return 0;
            try { return Double.parseDouble(s.strip()); }
            catch (NumberFormatException invalid) { return Double.NaN; }
        }
        return Double.NaN;
    }
    private static Object binary(ScriptProgram.Op op, Object a, Object b) {
        if (op == ScriptProgram.Op.EQ || op == ScriptProgram.Op.NE) {
            boolean equal = a instanceof Double x && b instanceof Double y ? x.doubleValue() == y.doubleValue()
                    : java.util.Objects.equals(a, b);
            return (op == ScriptProgram.Op.EQ) == equal;
        }
        if (op == ScriptProgram.Op.ADD && (a instanceof String || b instanceof String)) return display(a) + display(b);
        double x, y;
        boolean compare = switch (op) { case LT, LE, GT, GE -> true; default -> false; };
        if (compare && a instanceof String sa && b instanceof String sb) {
            x = sa.compareTo(sb);
            y = 0;
        } else { x = number(a); y = number(b); }
        return switch (op) {
            case ADD -> x + y;
            case SUB -> x - y;
            case MUL -> x * y;
            case DIV -> x / y;
            case REM -> x % y;
            case LT -> x < y;
            case LE -> x <= y;
            case GT -> x > y;
            case GE -> x >= y;
            default -> throw new AssertionError(op);
        };
    }
    private static int position(Object index, int size) {
        int i = (int) number(index);
        return i < 0 ? Math.max(0, size + i) : Math.min(i, size);
    }
    private boolean stringMethod(String method, int count) {
        Object end = count > 1 ? pop() : UNDEFINED;
        Object start = count > 0 ? pop() : UNDEFINED;
        if (!(pop() instanceof String value)) return false;
        push(switch (method) {
            case "trim" -> value.strip();
            case "toLowerCase" -> value.toLowerCase(java.util.Locale.ROOT);
            case "toUpperCase" -> value.toUpperCase(java.util.Locale.ROOT);
            case "includes" -> value.contains(display(start));
            case "startsWith" -> value.startsWith(display(start));
            case "endsWith" -> value.endsWith(display(start));
            case "indexOf" -> (double) value.indexOf(display(start));
            case "slice" -> {
                int first = position(start, value.length());
                int last = end == UNDEFINED ? value.length() : position(end, value.length());
                yield value.substring(first, Math.max(first, last));
            }
            default -> throw new AssertionError(method);
        });
        return true;
    }
    private void math(String method, int arity) {
        double b = arity == 2 ? number(pop()) : 0;
        double a = number(pop());
        push(switch (method) {
            case "floor" -> Math.floor(a);
            case "ceil" -> Math.ceil(a);
            case "abs" -> Math.abs(a);
            case "sqrt" -> Math.sqrt(a);
            case "min" -> Math.min(a, b);
            case "max" -> Math.max(a, b);
            case "pow" -> Math.pow(a, b);
            default -> throw new AssertionError(method);
        });
    }

    @Override int step(Cpu cpu, long now) {
        if (failure != null || service != null) return TYPE;
        if (bytes > capacity) return MEMORY;
        if (reading) {
            if (cpu.r[1] < 0 || cpu.r[1] > Machine.LINE_BYTES) return TYPE;
            push(new String(cpu.ram, 0, (int) cpu.r[1], StandardCharsets.UTF_8));
            reading = false;
            return bytes > capacity ? MEMORY : Cpu.BUDGET;
        }
        var ins = code.get(cpu.pc / 4);
        int arg = ins.arg(), next = cpu.pc + 4, event = Cpu.BUDGET;
        switch (ins.op()) {
            case PUSH -> push(ins.value());
            case LOAD -> push(stack[index(arg)]);
            case STORE -> set(index(arg), pop());
            case POP -> pop();
            case DUP -> push(stack[top - 1]);
            case NEG -> push(-number(pop()));
            case NOT -> push(!truth(pop()));
            case NUMBER -> push(number(pop()));
            case STRING -> push(display(pop()));
            case STRING_METHOD -> { if (!stringMethod((String) ins.value(), arg)) return TYPE; }
            case LENGTH -> {
                Object value = pop();
                if (value == null || value == UNDEFINED) return TYPE;
                push(value instanceof String text ? (double) text.length() : UNDEFINED);
            }
            case ADD, SUB, MUL, DIV, REM, LT, GT, LE, GE, EQ, NE -> {
                Object b = pop(), a = pop();
                push(binary(ins.op(), a, b));
            }
            case JUMP -> next = arg * 4;
            case JZ, JNZ -> { if (truth(pop()) == (ins.op() == ScriptProgram.Op.JNZ)) next = arg * 4; }
            case MATH -> math((String) ins.value(), arg);
            case CALL -> {
                var function = (ScriptProgram.Function) ins.value();
                if (bytes + 16 + 8 * (function.locals - function.arity) > capacity) return MEMORY;
                frame = new Frame(frame, top - function.arity, next);
                bytes += 16;
                while (top < frame.base + function.locals) push(UNDEFINED);
                next = function.entry * 4;
            }
            case RETURN -> {
                Object value = pop();
                while (top > frame.base) pop();
                next = frame.returnPc;
                frame = frame.parent;
                bytes -= 16;
                push(value);
            }
            case YIELD -> event = Cpu.YIELD;
            case SLEEP -> {
                double ticks = number(pop());
                if (ticks != Math.rint(ticks) || ticks < 1 || ticks > 72000) return TYPE;
                wakeAt = now + (long) ticks;
                event = TIMER;
            }
            case MPM -> {
                if (!(stack[top - arg] instanceof String name)) return TYPE;
                var encoder = StandardCharsets.UTF_8.newEncoder();
                if (!encoder.canEncode(name)) return invalidText();
                var values = new java.util.ArrayList<String>();
                for (int i = top - arg + 1; i < top; i++) {
                    String value = display(stack[i]);
                    if (!encoder.canEncode(value)) return invalidText();
                    values.add(value);
                }
                service = name;
                arguments = List.copyOf(values);
                for (int i = 0; i < arg; i++) pop();
                cpu.detail = 7;
                event = Cpu.SVC;
            }
            case INPUT -> {
                int free = Math.min(Machine.LINE_BYTES, (capacity - bytes - 8) / 2);
                if (free <= 0) return MEMORY;
                cpu.r[1] = cpu.base;
                cpu.r[2] = free;
                cpu.detail = 2;
                reading = true;
                event = Cpu.SVC;
            }
            case PRINT -> {
                var line = new StringBuilder();
                for (int i = top - arg; i < top; i++) {
                    if (i != top - arg) line.append(' ');
                    line.append(display(stack[i]));
                }
                if (!StandardCharsets.UTF_8.newEncoder().canEncode(line)) return invalidText();
                byte[] output = line.append('\n').toString().getBytes(StandardCharsets.UTF_8);
                if (output.length > Machine.LINE_BYTES) return OUTPUT;
                for (int i = 0; i < arg; i++) pop();
                if (bytes + output.length > capacity) return MEMORY;
                System.arraycopy(output, 0, cpu.ram, 0, output.length);
                cpu.r[1] = cpu.base;
                cpu.r[2] = output.length;
                cpu.detail = 1;
                event = Cpu.SVC;
            }
            case EXIT -> {
                double result = arg == 0 ? 0 : number(pop());
                if (!Double.isFinite(result) || result != Math.rint(result) || Math.abs(result) > 9_007_199_254_740_991L)
                    return TYPE;
                cpu.r[1] = (long) result;
                event = Cpu.SVC;
            }
            default -> throw new AssertionError(ins.op());
        }
        if (bytes > capacity) return MEMORY;
        cpu.pc = next;
        return event;
    }
}
