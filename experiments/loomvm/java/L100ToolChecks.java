import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;

final class L100ToolChecks {
    private static final String K = "TFZNMQEBAAAkAAAAAAAAADQAAQABIQAAAQIIADIAAAABMQAANAAEADMAAAA0AAMAIgD9/w==";
    private static final String U = "TFZNMQEAAAAUAAAAAAAAAAEBBgABAgcABBECABcBgAIwAAAA";

    static void check() {
        boot(true, K, """
                HOST 1
                ADDI r1, r2, 0
                ADDI r2, r0, 8
                RUN
                ADDI r1, r3, 0
                HOST 4
                idle:
                WAIT
                HOST 3
                JAL r0, idle
                """);
        boot(false, U, """
                ADDI r1, r0, 6
                ADDI r2, r0, 7
                MUL r1, r1, r2
                SD r1, r0, 640
                SVC 0
                """);
        instructions();
        images();
    }

    private static void boot(boolean kernel, String text, String source) {
        byte[] code = L100Assembler.assemble(source);
        var image = L100Image.decode(text, kernel);
        if (!text.equals(L100Image.encode(code, kernel, 0))
                || image.entry() != 0 || !Arrays.equals(code, image.code()))
            throw new AssertionError("Unexpected boot image " + (kernel ? "K" : "U"));
        image.code()[0] ^= 1;
        if (!Arrays.equals(code, image.code())) throw new AssertionError("Mutable image");
        reject("wrong role", () -> L100Image.decode(text, !kernel));
    }

    private static void encoding(String source, String hex) {
        String actual = HexFormat.of().formatHex(L100Assembler.assemble(source));
        if (!actual.equals(hex)) throw new AssertionError(source + " encoded as " + actual);
    }

    private static void instructions() {
        encoding("  // comment\r\n\r\nnop\nYIELD\nHOST 65535\nSVC 4660", "00000000310000003400ffff30003412");
        encoding("addi R15,r0,-32768\nADDI r1,r2,32767", "010f00800121ff7f");
        encoding("ADDI r8,r0,'ls'\nADDI r6,r0,'t '\nADDI r7,r0,'/'", "01086c730106742001072f00");
        encoding("JAL r0,end\nTEXT 512, \"abc\"\nend:\nWAIT",
                "22000500010661621506000201066300140602020104030033000000");
        encoding("PREPEND \"XY\"", "0133feff01065800143600000106590014360100");
        reject("long prefix", () -> L100Assembler.assemble("PREPEND \"" + "A".repeat(129) + "\""));
        int op = 2;
        for (String name : "ADD SUB MUL DIV REM SLT SLTU AND OR XOR SHL SHR SAR".split(" "))
            encoding(name + " r1, r14, r15", "%02xe10f00".formatted(op++));
        op = 0x10;
        for (String name : "LBU LHU LWU LD SB SH SW SD".split(" "))
            encoding(name + " r2, r15, -8", "%02xf2f8ff".formatted(op++));
        encoding("""
                start:
                BEQ r1, r2, tail
                BNE r1, r2, start
                tail:
                JAL r14, start
                JALR r0, r14, 0
                """, "202101002121feff220efdff23e00000");
        encoding("JAL r0,-32768\nBEQ r1,r0,32767", "220000802001ff7f");
        for (String bad : new String[]{null, "", "// empty", "missing", "NOP 0", "WAIT r1",
                "ADD r1,,r3", "ADD r1,r2,16", "LD r16,r0,0", "SB r0,r-1,0", "JAL r0,unknown",
                "here: NOP", "here:\nNOP\nhere:\nWAIT", "NOP\ntail:", "1bad:\nNOP",
                "ADDI r1,r0,32768", "LD r1,r0,-32769", "JAL r1,32768", "SVC -1", "HOST 65536",
                "HOST 4294967296", "JALR r0,r1,label\nlabel:\nNOP", "ADDI r8,r0,'cat'", "ADDI r8,r0,'中'",
                "TEXT 639, \"a\"", "TEXT 638, \"bad\"", "TEXT 128, \"bad\"", "TEXT 512, \"中\""})
            reject(bad, () -> L100Assembler.assemble(bad));
    }

    private static void images() {
        String source = "NOP\n".repeat(3068);
        byte[] max = L100Assembler.assemble(source);
        String text = L100Image.encode(max, false, 12268);
        var image = L100Image.decode(text, false);
        if (text.length() != 16384 || max.length != 12272 || image.entry() != 12268
                || !Arrays.equals(max, image.code())) throw new AssertionError("Maximum image");
        reject("extra word", () -> L100Assembler.assemble(source + "NOP"));
        reject("null code", () -> L100Image.encode(null, true, 0));
        for (int size : new int[]{0, 3, 6, 12276}) {
            reject("size " + size, () -> L100Image.encode(new byte[size], true, 0));
            byte[] raw = Arrays.copyOf(Base64.getDecoder().decode(K), 16 + size);
            ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).putInt(8, size);
            reject("encoded size " + size, () -> L100Image.decode(Base64.getEncoder().encodeToString(raw), true));
        }
        for (int entry : new int[]{-4, 2, 4})
            reject("entry " + entry, () -> L100Image.encode(new byte[4], true, entry));
        for (String bad : new String[]{null, "", "AAAA", K + "\n", K + "AAAA", K.replace("w==", "x=="),
                K.replace("==", ""), K.replace('/', '_'), K.substring(0, K.length() - 4)})
            reject(bad, () -> L100Image.decode(bad, true));
        for (int offset : new int[]{0, 4, 5, 6, 7, 8, 11, 12, 15}) {
            byte[] raw = Base64.getDecoder().decode(K);
            raw[offset] ^= (byte) (offset == 8 ? 4 : 2);
            reject("header byte " + offset, () -> L100Image.decode(Base64.getEncoder().encodeToString(raw), true));
        }
        byte[] raw = {0, 1, 0, 0};
        if (!Arrays.equals(raw, L100Image.decode(L100Image.encode(raw, false, 0), false).code()))
            throw new AssertionError("Instruction bytes changed");
    }

    private static void reject(String label, Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Accepted invalid input " + label);
    }
}
