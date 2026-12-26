import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

final class Cpu {
    static final int DEVELOPMENT_DATA = 524_288;
    static final int BUDGET = 0, FETCH = 1, ILLEGAL = 2, PRIV = 3, DIV_ZERO = 4, BOUNDS = 5, ALIGN = 6;
    static final int SVC = 0x30, YIELD = 0x31, RUN = 0x32, WAIT = 0x33, HOST = 0x34;
    private static final VarHandle H = MethodHandles.byteArrayViewVarHandle(short[].class, ByteOrder.LITTLE_ENDIAN);
    private static final VarHandle W = MethodHandles.byteArrayViewVarHandle(int[].class, ByteOrder.LITTLE_ENDIAN);
    private static final VarHandle L = MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.LITTLE_ENDIAN);

    private final boolean kernel;
    private final int[] code;
    final int base;
    final byte[] ram;
    final long[] r = new long[16];
    int pc, spent, detail;

    Cpu(byte[] raw, boolean kernel) {
        this(raw, kernel, kernel ? 512 : 256, 0);
    }

    Cpu(byte[] raw, boolean kernel, int dataBytes, int entry) {
        this(raw, kernel, dataBytes, entry, false);
    }

    Cpu(byte[] raw, boolean kernel, int dataBytes, int entry, boolean development) {
        this(decode(raw, kernel, dataBytes, development), kernel, dataBytes, entry);
    }

    Cpu(Cpu image) {
        this(image.code, image.kernel, image.ram.length, 0);
    }

    Cpu(int dataBytes) {
        kernel = false;
        code = new int[0];
        base = 640;
        ram = new byte[dataBytes];
        r[15] = (base + dataBytes) & ~7;
    }

    static Cpu forSource(int[] words, int dataBytes, boolean development) {
        validate(words.length * 4, false, dataBytes, development);
        return new Cpu(words, false, dataBytes, 0);
    }

    private static void validate(int length, boolean kernel, int dataBytes, boolean development) {
        int limit = development ? L100Image.DEVELOPMENT_MAX_CODE : L100Image.MAX_CODE;
        if (length <= 0 || (length & 3) != 0 || length > limit)
            throw new IllegalArgumentException("Invalid code length");
        if (kernel ? dataBytes != 512 : dataBytes < 256 || dataBytes > (development ? DEVELOPMENT_DATA : 65536 - 128))
            throw new IllegalArgumentException("Invalid data window");
    }

    private static int[] decode(byte[] raw, boolean kernel, int dataBytes, boolean development) {
        validate(raw.length, kernel, dataBytes, development);
        int[] code = new int[raw.length / 4];
        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(code);
        return code;
    }

    private Cpu(int[] code, boolean kernel, int dataBytes, int entry) {
        if (entry < 0 || (entry & 3) != 0 || entry >= code.length * 4)
            throw new IllegalArgumentException("Invalid entry PC");
        this.kernel = kernel;
        this.code = code;
        pc = entry;
        base = kernel ? 128 : 640;
        ram = new byte[dataBytes];
        r[15] = kernel ? 384 : (base + ram.length) & ~7;
    }

    long digest() {
        long h = pc;
        for (long value : r) h = h * 31 + value;
        for (byte value : ram) h = h * 31 + Byte.toUnsignedInt(value);
        return h;
    }

    private int stop(int reason, int at, int used) {
        pc = at;
        spent = used;
        return reason;
    }

    int run(int fuel) {
        detail = 0;
        int at = pc;
        for (int used = 1; used <= fuel; used++) {
            if ((at & 3) != 0 || (at >>> 2) >= code.length) return stop(FETCH, at, used);
            int word = code[at >>> 2];
            int op = word & 255, d = word >>> 8 & 15, s = word >> 16;
            long a = r[word >>> 12 & 15];
            int next = at + 4;
            long value;
            switch (op) {
                case 0 -> {
                    if (word != 0) return stop(ILLEGAL, at, used);
                    at = next;
                    continue;
                }
                case 1 -> value = a + s;
                case 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14 -> {
                    if ((word >>> 20) != 0) return stop(ILLEGAL, at, used);
                    long b = r[s];
                    if ((op == 5 || op == 6) && b == 0) return stop(DIV_ZERO, at, used);
                    value = switch (op) {
                        case 2 -> a + b;
                        case 3 -> a - b;
                        case 4 -> a * b;
                        case 5 -> a / b;
                        case 6 -> a % b;
                        case 7 -> a < b ? 1 : 0;
                        case 8 -> Long.compareUnsigned(a, b) < 0 ? 1 : 0;
                        case 9 -> a & b;
                        case 10 -> a | b;
                        case 11 -> a ^ b;
                        case 12 -> a << b;
                        case 13 -> a >>> b;
                        case 14 -> a >> b;
                        default -> throw new AssertionError();
                    };
                }
                case 0x10, 0x11, 0x12, 0x13, 0x14, 0x15, 0x16, 0x17 -> {
                    int width = 1 << (op & 3);
                    long addr = a + s;
                    if (a < 0 || addr < base || addr > base + ram.length - width)
                        return stop(BOUNDS, at, used);
                    if ((addr & (width - 1)) != 0) return stop(ALIGN, at, used);
                    int i = (int) addr - base;
                    if (op >= 0x14) {
                        switch (width) {
                            case 1 -> ram[i] = (byte) r[d];
                            case 2 -> H.set(ram, i, (short) r[d]);
                            case 4 -> W.set(ram, i, (int) r[d]);
                            case 8 -> L.set(ram, i, r[d]);
                        }
                        at = next;
                        continue;
                    }
                    value = switch (width) {
                        case 1 -> Byte.toUnsignedInt(ram[i]);
                        case 2 -> Short.toUnsignedInt((short) H.get(ram, i));
                        case 4 -> Integer.toUnsignedLong((int) W.get(ram, i));
                        case 8 -> (long) L.get(ram, i);
                        default -> throw new AssertionError();
                    };
                }
                case 0x20, 0x21 -> {
                    if ((r[d] == a) == (op == 0x20)) {
                        next += s * 4;
                        if ((next >>> 2) >= code.length) return stop(FETCH, at, used);
                    }
                    at = next;
                    continue;
                }
                case 0x22, 0x23 -> {
                    if (op == 0x22 && (word & 0xf000) != 0) return stop(ILLEGAL, at, used);
                    long target = op == 0x22 ? next + s * 4 : a + s;
                    if (a < 0 || target < 0 || target >= 4 * code.length || (target & 3) != 0)
                        return stop(FETCH, at, used);
                    value = next;
                    next = (int) target;
                }
                case SVC, YIELD, RUN, WAIT, HOST -> {
                    boolean call = op == SVC || op == HOST;
                    if ((word & 0xff00) != 0 || (!call && s != 0)) return stop(ILLEGAL, at, used);
                    if (kernel != (op >= RUN)) return stop(PRIV, at, used);
                    detail = word >>> 16;
                    return stop(op, next, used);
                }
                default -> { return stop(ILLEGAL, at, used); }
            }
            if (d != 0) r[d] = value;
            at = next;
        }
        return stop(BUDGET, at, fuel);
    }
}
