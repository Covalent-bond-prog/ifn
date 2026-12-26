import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.function.BooleanSupplier;

final class GuestSourceChecks {
    private static final String FILE = "/home/test.ls";
    private static final String PROGRAM = """
            import 'arithmetic' as math;
            let total=0; for(let i=0;i<6;i++){total+=math.add(i, 1);}
            yield(); if(total==21){return total*2;} return -1;
            """;

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    static void check(GuestDisk boot) {
        boundaries();
        String kernel = boot.source("/os/kernel.lvm");
        var disk = new GuestDisk(Map.of("/os/kernel.lvm", kernel, FILE, PROGRAM,
                "/home/arithmetic.ls", "fn add(x,y){return x+y;}", "/bin/answer.lvm", boot.source("/bin/answer.lvm")), null);
        byte[] code = LoomCompiler.compile(disk, FILE);
        for (int grant = 1; grant <= 256; grant++) {
            var reference = new Cpu(code, false);
            var source = new LoomSource(LoomCompiler.prepare(disk, FILE), 256, false);
            compare(source, reference, grant);
        }
        for (int grant : new int[]{1, 2, 3, 31, 32, 137, 256}) checkMachine(disk, grant);
        interrupt(disk);
        System.out.println("LS deferred statements, 2:1 user CU, odd grants, IRQs and process isolation passed");
    }

    private static void boundaries() {
        var disk = new GuestDisk(Map.of(FILE, "let first=7; let second=6; return first*second;"), null);
        var plan = LoomCompiler.prepare(disk, FILE);
        var words = new int[plan.size()];
        var eager = ByteBuffer.wrap(LoomCompiler.compile(disk, FILE)).order(ByteOrder.LITTLE_ENDIAN);
        plan.emit(0, words);
        require(words[0] == eager.getInt(0) && words[1] == eager.getInt(4) && words[2] == 0 && eager.getInt(8) != 0,
                "First statement generated its same-line successor");
        plan.emit(2, words);
        require(words[2] == eager.getInt(8) && words[4] == 0, "Statement boundary lost");
    }

    private static void compare(LoomSource source, Cpu reference, int grant) {
        int credit = 0, billed = 0, executed = 0;
        for (int n = 0; n < 4096; n++) {
            int event = source.run(grant);
            int expected = reference.run((grant + credit) / 2);
            int used = source.cpu.spent;
            require(used > 0 && used <= grant && event == expected && reference.digest() == source.cpu.digest()
                    && reference.detail == source.cpu.detail, "LS divergence at grant " + grant);
            billed += used;
            executed += reference.spent;
            credit = billed - 2 * executed;
            require(credit == 0 || credit == 1 && event == Cpu.BUDGET, "Invalid partial charge");
            if (event == Cpu.SVC) {
                require(source.cpu.detail == 0 && source.cpu.r[1] == 42 && billed == 2 * executed, "LS exit or CU");
                return;
            }
            require(event == Cpu.BUDGET || event == Cpu.YIELD, "LS fault " + event);
        }
        throw new AssertionError("Source stalled");
    }

    private static Machine boot(GuestDisk disk) {
        var k = disk.kernel();
        var m = new Machine(k.code(), 2048, 1, 640, k.entry(), disk);
        idle(m, 256);
        return m;
    }

    private static void until(Machine m, int grant, BooleanSupplier done) {
        for (int i = 0; !done.getAsBoolean() && i < 50_000; i++) {
            int used = LoomGuest.tick(m, grant, 0);
            require(used >= m.spent && used <= grant && m.fault == 0 && LoomGuest.word(m, LoomGuest.STATUS) >= 0,
                    "Source task exceeded budget or faulted");
            m.log.clear();
        }
        require(done.getAsBoolean(), "No progress");
    }

    private static void idle(Machine m, int grant) {
        until(m, grant, () -> m.sleep && m.irq == 0 && m.pending() == 0 && m.taskCount() == 0);
    }

    private static long run(Machine m, String line, int grant, int exits) {
        long start = m.userCu();
        m.input(line);
        idle(m, grant);
        require(LoomGuest.word(m, LoomGuest.EXITS) == exits && LoomGuest.word(m, LoomGuest.RESULT) == 42
                && m.freeBytes() == 768, "Launch failed or leaked: " + line);
        return m.userCu() - start;
    }

    private static void checkMachine(GuestDisk disk, int grant) {
        Machine m = boot(disk);
        m.input("lsc " + FILE + " -o /bin/profile.exl");
        idle(m, grant);
        require(m.userCu() == 0, "Compilation charged as execution");
        long direct = run(m, "run " + FILE, grant, 1);
        long image = run(m, "run /bin/profile.exl", grant, 2);
        require(image > 0 && direct == 2 * image && run(m, "run /bin/profile", grant, 3) == image
                && run(m, "run profile", grant, 4) == image && run(m, "profile", grant, 5) == image,
                "Launch fee mismatch at " + grant);
        if (grant == 2) System.out.printf("K0 loop with import: source %d user CU, EXL %d user CU%n", direct, image);
        m.stop();
    }

    private static void interrupt(GuestDisk disk) {
        Machine m = boot(disk);
        m.input("run " + FILE);
        until(m, 1, () -> m.userCu() == 1);
        var first = m.userCpu(1);
        require(first.pc == 0 && m.quantum == 31 && m.tickBudget(0, 4) == 0 && m.activeHandle() == 0,
                "Partial instruction executed or failed to yield");
        until(m, 1, () -> m.userCu() == 2);
        require(first.pc == 4, "IRQ discarded a partial payment");
        until(m, 1, () -> m.userCu() == 3);
        m.revoke(1);
        idle(m, 2);
        require(m.freeBytes() == 768, "Revoke leaked memory");
        m.input("run " + FILE);
        until(m, 1, () -> m.userCu() == 4);
        require(m.userCpu(2).pc == 0, "Reused previous process payment");
        idle(m, 3);
        require(LoomGuest.word(m, LoomGuest.RESULT) == 42 && m.freeBytes() == 768, "Retry failed");
        m.stop();
    }
}
