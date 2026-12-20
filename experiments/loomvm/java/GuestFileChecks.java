import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.BooleanSupplier;

public final class GuestFileChecks {
    private static final String OUTPUT = "/home/out.asm", PROGRAM = "/bin/out.exl";

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void reject(Runnable action) {
        try { action.run(); }
        catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Missing rejection");
    }

    private static int until(Machine m, int grant, BooleanSupplier done) {
        int devices = 0;
        for (int i = 0; !done.getAsBoolean() && i < 200_000; i++) {
            int used = LoomGuest.tick(m, grant, 0);
            require(used >= m.spent && used <= grant && m.fault == 0 && LoomGuest.word(m, LoomGuest.STATUS) >= 0,
                    "File I/O budget or kernel fault");
            devices += used - m.spent;
        }
        require(done.getAsBoolean(), "File I/O stalled at " + m.kernel.pc);
        return devices;
    }

    private static int idle(Machine m, int grant) {
        return until(m, grant, () -> m.sleep && m.pending() == 0 && m.irq == 0 && m.taskCount() == 0);
    }

    private static Machine start(GuestDisk disk, boolean prompt) {
        L100Image kernel = disk.kernel();
        var m = new Machine(kernel.code(), disk.development() ? Machine.DEVELOPMENT_RAM : 2048,
                1, 640, kernel.entry(), disk);
        m.disableLanguageServices();
        idle(m, 256);
        if (prompt) {
            m.input("");
            idle(m, 256);
        }
        m.log.clear();
        return m;
    }

    private static String text(int address, String value) {
        var out = new StringBuilder();
        for (byte b : value.getBytes(StandardCharsets.UTF_8))
            out.append("ADDI r7,r0,").append(b).append("\nSB r7,r0,").append(address++).append('\n');
        return out.append("SB r0,r0,").append(address).append('\n').toString();
    }

    private static String copy(String from, String to) {
        return text(640, from) + text(704, to) + """
                next:
                    ADDI r1,r0,640
                    ADDI r2,r8,0
                    ADDI r3,r0,768
                    ADDI r4,r0,120
                    SVC 3
                    SLT r7,r1,r0
                    BNE r7,r0,done
                    BEQ r1,r0,commit
                    ADDI r4,r1,0
                    ADDI r1,r0,704
                    SVC 4
                    BNE r1,r4,done
                    ADD r8,r8,r1
                    JAL r0,next
                commit:
                    ADDI r1,r0,704
                    SVC 5
                done:
                    SVC 0
                """;
    }

    private static String stage(String path, String value) {
        return text(640, path) + text(768, value) + """
                ADDI r1,r0,640
                ADDI r2,r0,0
                ADDI r3,r0,768
                ADDI r4,r0,%d
                SVC 4
                """.formatted(value.getBytes(StandardCharsets.UTF_8).length);
    }

    private static void result(Machine m, long id, int expected) {
        long value = LoomGuest.word(m, LoomGuest.RESULT);
        require(LoomGuest.word(m, LoomGuest.EXIT_HANDLE) == id && value == expected,
                "Expected exit " + id + " = " + expected + ", got " + value);
    }

    private static int run(Machine m, String source, int expected, int grant) {
        int free = m.freeBytes();
        long id = m.admit(L100Assembler.assemble(source));
        int devices = idle(m, grant);
        result(m, id, expected);
        require(m.freeBytes() == free, "RAM leak");
        return devices;
    }

    private static void transfers(GuestDisk image) {
        String sample = "a".repeat(119) + "🧶" + "ok".repeat(80);
        String kernel = image.source("/os/kernel.lvm");
        var disk = new GuestDisk(Map.of("/os/kernel.lvm", kernel, "/bin/rom", "", "/home/rom", ""),
                Map.of("/in", sample, "/image", image.source("/bin/answer.lvm")));
        for (int grant : new int[]{1, 2, 256}) {
            Machine m = start(disk, false);
            require(run(m, copy("/data/in", OUTPUT), 0, grant) == 40, "Unexpected transfer charge");
            require(m.fileText(OUTPUT).equals(sample), "UTF-8 split on a transfer boundary");
            require(run(m, copy("/data/image", PROGRAM), 0, grant) == 16, "Executable transfer charge");
            run(m, copy("/data/image", "/bin/legacy.lvm"), 0, grant);
            String saved = m.fileText(PROGRAM);
            run(m, copy("/os/kernel.lvm", PROGRAM), -6, grant);
            run(m, copy("/data/in", PROGRAM), -6, grant);
            require(m.fileText(PROGRAM).equals(saved) && m.fileText("/bin/legacy.lvm").equals(saved), "Replaced image");
            run(m, stage(OUTPUT, "new") + "ADDI r1,r0,640\nSVC 6\nSVC 0", 0, grant);
            run(m, stage(OUTPUT, "partial") + "SVC 0", 7, grant);
            require(m.fileText(OUTPUT).equals(sample), "Published partial output");
            reject(() -> disk.source(OUTPUT));
        }
        Machine m = start(disk, false);
        for (String name : new String[]{"/home/rom", "/os/kernel.lvm", "/bin/rom", "/data/in", "/home/new.exl",
                "/home/a/b", "/bin/a.asm"}) run(m, stage(name, "bad") + "SVC 0", -3, 256);
        run(m, stage("/home/../x", "bad") + "SVC 0", -1, 256);
        run(m, copy("/data/no", OUTPUT), -2, 256);
        run(m, "ADDI r1,r0,639\nSVC 3\nSVC 0", -1, 256);
        run(m, "ADDI r1,r0,895\nSB r1,r1,0\nSVC 3\nSVC 0", -1, 256);
        for (String args : new String[]{"895,2", "639,1", "768,121", "768,-1"}) {
            String[] pair = args.split(",");
            run(m, text(640, "/data/in") + "ADDI r1,r0,640\nADDI r3,r0," + pair[0]
                    + "\nADDI r4,r0," + pair[1] + "\nSVC 3\nSVC 0", -1, 256);
        }
        run(m, stage(OUTPUT, "one") + "ADDI r1,r0,640\nADDI r2,r0,2\nSVC 4\nSVC 0", -4, 256);
        run(m, stage(OUTPUT, "one") + "ADDI r1,r0,640\nADDI r2,r0,3\nADDI r4,r0,1\n"
                + "ADDI r7,r0,255\nSB r7,r0,768\nSVC 4\nADDI r1,r0,640\nSVC 5\nSVC 0", -6, 256);
        reject(() -> m.fileText(OUTPUT));
    }

    private static void isolation(GuestDisk image) {
        Machine m = start(image, false);
        long a = m.admit(L100Assembler.assemble(stage(OUTPUT, "late") + """
                ADDI r9,r0,2048
                wait:
                    ADDI r9,r9,-1
                    BNE r9,r0,wait
                    ADDI r1,r0,640
                    SVC 5
                    SVC 0
                """));
        until(m, 1, () -> m.userCpu(a).r[9] > 0);
        reject(() -> m.fileText(OUTPUT));
        long b = m.admit(L100Assembler.assemble(text(640, OUTPUT) + "ADDI r1,r0,640\nSVC 5\nSVC 0"));
        until(m, 1, () -> m.userState(b) == 0);
        result(m, b, -4);
        long c = m.admit(L100Assembler.assemble(stage(OUTPUT, "first") + "ADDI r1,r0,640\nSVC 5\nSVC 0"));
        until(m, 1, () -> m.userState(c) == 0);
        result(m, c, 0);
        idle(m, 256);
        result(m, a, -7);
        require(m.fileText(OUTPUT).equals("first"), "Stale commit overwrote another task");
        long interrupted = m.admit(L100Assembler.assemble(stage(OUTPUT, "lost") + "ADDI r1,r0,640\nSVC 5\nSVC 0"));
        until(m, 1, () -> m.pending() == 1 && m.userCpu(interrupted).detail == 5);
        for (int i = 0; i < 3; i++)
            require(m.tickBudget(0, 0) == 0 && m.tickBudget(1, 0) == 1 && m.fileText(OUTPUT).equals("first"),
                    "Unpaid commit");
        m.revoke(interrupted);
        idle(m, 256);
        require(m.fileText(OUTPUT).equals("first") && m.freeBytes() == 768, "Revoked caller published output");
        reject(() -> start(image, false).fileText(OUTPUT));
    }

    private static void development(GuestDisk image) {
        byte[] large = new byte[L100Image.DEVELOPMENT_MAX_CODE];
        byte[] answer = L100Assembler.assemble("ADDI r1,r0,42\nSVC 0");
        int entry = large.length - answer.length;
        System.arraycopy(answer, 0, large, entry, answer.length);
        String capsule = L100Image.encode(large, false, entry, true);
        require(capsule.length() == L100Image.DEVELOPMENT_MAX_TEXT, "Development image size");
        reject(() -> L100Image.encode(large, false, entry));
        reject(() -> L100Image.decode(capsule, false));
        reject(() -> L100Image.decode(capsule, true, true));
        reject(() -> L100Image.encode(new byte[large.length + 4], false, 0, true));
        reject(() -> new GuestDisk(Map.of("/oversize", capsule), null));
        reject(() -> start(image, false).admit(large, entry));
        var disk = GuestDisk.development(Map.of("/os/kernel.lvm", image.source("/os/kernel.lvm")), Map.of("/in", capsule));
        Machine m = start(disk, true);
        int free = m.freeBytes();
        long id = m.admit(L100Assembler.assemble(copy("/data/in", PROGRAM)));
        require(m.userCpu(id).ram.length == 524_288 && free == 1_048_320, "Development board capacity");
        int cost = idle(m, 256);
        result(m, id, 0);
        require(m.fileText(PROGRAM).equals(capsule) && m.freeBytes() == free, "Large file or memory mismatch");
        m.input("run " + PROGRAM);
        idle(m, 256);
        result(m, id + 1, 42);
        require(m.freeBytes() == free, "Development task leak");
        System.out.printf("K0 copied %d B canonical U image and ran entry %d (copy used %d device CU)%n",
                capsule.length(), entry, cost);
    }

    static void check(GuestDisk image) {
        transfers(image);
        isolation(image);
        development(image);
        for (String command : new String[]{"run /home/hello.ls", "check /home/hello.ls", "js /home/demo.js",
                "sfm /home/move.sfm", "lsc /home/hello.ls -o /bin/hidden.exl"}) {
            Machine m = start(image, true);
            m.input(command);
            try { idle(m, 256); }
            catch (AssertionError blocked) {
                if (blocked.getMessage().startsWith("Host language services disabled")) continue;
                throw blocked;
            }
            throw new AssertionError("Allowed host service for " + command);
        }
        System.out.println("K0 file transfer, atomic commit, cancellation, task isolation and host language guard passed");
    }

    public static void main(String[] args) throws IOException {
        check(GuestDisk.mount(Path.of(args[0])));
    }
}
