import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

public final class LoomGuestChecks {
    private final L100Image kernel;
    private final byte[] answer;

    private LoomGuestChecks(Path disk) throws IOException {
        kernel = LoomGuest.load(disk.resolve("os/kernel.lvm"), true);
        answer = LoomGuest.load(disk.resolve("bin/answer.lvm"), false).code();
    }

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    private static long read(Machine m, int address) {
        return LoomGuest.word(m, address);
    }

    private static boolean idle(Machine m) {
        return m.sleep && m.pending() == 0 && m.taskCount() == 0 && m.irq == 0;
    }

    private static int step(Machine m, int grant, int edges) {
        int used = LoomGuest.tick(m, grant, edges);
        check(used >= m.spent && used <= grant && m.fault == 0, "Budget or kernel fault at " + m.kernel.pc);
        return used;
    }

    private static void until(Machine m, int grant, BooleanSupplier finished) {
        for (int i = 0; i < 4096 && !finished.getAsBoolean(); i++) step(m, grant, 0);
        check(finished.getAsBoolean(), "No progress at K.PC " + m.kernel.pc + ", grant " + grant);
    }

    private static void reject(Machine m, byte[] code, String expected) {
        int free = m.freeBytes(), count = m.taskCount();
        try {
            m.admit(code);
            throw new AssertionError("Unexpected admission");
        } catch (IllegalStateException ex) {
            check(ex.getMessage().contains(expected), "Unexpected rejection " + ex);
            check(m.freeBytes() == free && m.taskCount() == count, "Rejection changed state");
        }
    }

    private void startup(int grant) {
        Machine m = LoomGuest.powerOn(kernel);
        int ticks = 0, logged = 0, total = 0, device = 0;
        while (!idle(m) && ticks < 512) {
            int used = step(m, grant, 0);
            total += used;
            device += used - m.spent;
            ticks++;
            if (logged == 0 && !m.log.isEmpty()) logged = ticks;
        }
        check(idle(m) && read(m, LoomGuest.STATUS) == 1, "Startup grant " + grant);
        check(m.log.size() == 1 && new String(m.log.getFirst(), StandardCharsets.UTF_8).equals("LoomOS L100 OK"),
                "Missing or duplicate console write");
        check(device == 8 && read(m, 128) == (1L << 32) + 2048 && read(m, 136) == 2, "Board snapshot");
        if (grant == 2) {
            check(logged == 41 && ticks == 55 && total == 109, "Onboard boot changed");
            System.out.printf("Onboard boot passed in %d ticks, %d CU including %d device CU%n", ticks, total, device);
        }
        int pc = m.kernel.pc;
        for (int i = 0; i < 32; i++) check(step(m, grant, 0) == 0 && pc == m.kernel.pc, "Idle spin");
        long id = m.admit(answer);
        check(step(m, 0, 0) == 0 && !m.sleep && pc == m.kernel.pc, "Zero-CU wake");
        until(m, grant, () -> idle(m));
        check(read(m, LoomGuest.RESULT) == 42 && read(m, LoomGuest.EXIT_HANDLE) == id
                && read(m, LoomGuest.EXITS) == 1 && m.freeBytes() == 1408, "Exit and reclaim");
    }

    private void devices() {
        Machine m = LoomGuest.powerOn(kernel);
        until(m, 1, () -> m.pending() == 1 && m.sleep);
        m.tick(16, 4, 0);
        check(m.sleep && m.pending() == 1 && m.log.isEmpty() && m.fault == 0, "Spurious wake");
        m.admit(answer);
        until(m, 1, () -> idle(m));
        check(m.log.size() == 1 && read(m, LoomGuest.RESULT) == 42, "Lost ticket or TASK during boot");
        Machine broken = new Machine(kernel.code(), 2048, 0, 0);
        broken.admit(answer);
        until(broken, 2, () -> read(broken, LoomGuest.STATUS) < 0);
        check(read(broken, LoomGuest.STATUS) == -2 && broken.log.isEmpty(), "Bad I/O passed startup");
        check(step(broken, 256, 4) == 0 && broken.taskCount() == 0, "Failed boot restarted on IRQ");
        reject(broken, answer, "IFN-1203");
        m.admit(answer);
        for (int i = 0; i < 64; i++) step(m, 2, 4);
        until(m, 2, () -> idle(m));
        check(read(m, LoomGuest.EXITS) == 2 && read(m, LoomGuest.RESULT) == 42, "No recovery after IRQ burst");
    }

    private void isolation() {
        Machine m = LoomGuest.powerOn(kernel);
        long a = m.admit(L100Assembler.assemble("ADDI r1,r0,37\nSD r1,r0,640\nYIELD\nJAL r0,-2"));
        long b = m.admit(L100Assembler.assemble("DIV r0,r0,r0\nADDI r1,r0,58\nSD r1,r0,640\nJAL r0,-1"), 4);
        check(m.freeBytes() == 320 && m.userCpu(a).r[15] == 1216 && m.userCpu(b).r[15] == 896, "Partition sizes");
        reject(m, answer, "IFN-1102");
        until(m, 1, () -> m.activeHandle() == b && m.userCpu(b).ram[0] == 58);
        Cpu removed = m.userCpu(b);
        check(m.userCpu(a).ram[0] == 37, "User windows overlap");
        m.revoke(b);
        check(m.kernel.r[1] == 6 && m.kernel.r[2] == 1 && m.kernel.r[3] == b && m.quantum == 0,
                "Revocation interrupted wrong user");
        check(Arrays.equals(removed.r, new long[16]) && Arrays.equals(removed.ram, new byte[256]), "Old data retained");
        long c = m.admit(answer);
        check(c > b && m.userCpu(c).ram[0] == 0, "Reused handle or RAM");
        until(m, 2, () -> m.userState(c) == 0);
        m.revoke(a);
        until(m, 2, () -> idle(m));
        check(m.freeBytes() == 1408 && read(m, LoomGuest.RESULT) == 42, "Release after revoke");
    }

    private void scheduler() {
        Machine m = new Machine(kernel.code(), 1_049_600, 1024, 0);
        long loop = m.admit(L100Assembler.assemble("ADDI r9,r9,1\nJAL r0,-2"));
        long bad = m.admit(L100Assembler.assemble("NOP\nSD r1,r0,632"));
        long unknown = m.admit(L100Assembler.assemble("SVC 65535\nSVC 0"));
        for (int i = 0; i < 5; i++) m.admit(answer);
        reject(m, answer, "IFN-1602");
        until(m, 1, () -> m.taskCount() == 1);
        check(m.userState(loop) == 1 && m.userCpu(loop).r[9] > 0, "Infinite loop blocked or was killed");
        check(read(m, LoomGuest.FAULTS) == 1 && read(m, LoomGuest.FAULT) == Cpu.BOUNDS
                && read(m, LoomGuest.FAULT_PC) == 4 && read(m, LoomGuest.FAULT_HANDLE) == bad, "User fault");
        check(read(m, LoomGuest.EXITS) == 6 && m.userState(unknown) == 0, "Round robin");
        m.revoke(loop);
        until(m, 1, () -> idle(m));
        check(m.freeBytes() == 1_048_960, "Leak after eight tasks");
        m.admit(L100Assembler.assemble("SVC 123\nSVC 0"));
        until(m, 1, () -> idle(m));
        check(read(m, LoomGuest.RESULT) == -1, "Bad SVC reply");
    }

    private void factories() {
        Machine[] machines = new Machine[64];
        for (int i = 0; i < machines.length; i++) {
            Machine m = machines[i] = LoomGuest.powerOn(kernel);
            m.admit(answer);
            m.admit(L100Assembler.assemble("ADDI r1,r0," + i + "\nYIELD\nSVC 0"));
        }
        for (int t = 0; t < 512; t++) {
            for (int i = 0; i < machines.length; i++) {
                int grant = (t + i) % 11 == 0 ? 0 : (i % 2 == 0 ? 2 : 64);
                step(machines[i], grant, t == 7 ? 4 : 0);
            }
        }
        for (int i = 0; i < machines.length; i++) {
            Machine m = machines[i];
            check(idle(m) && m.log.size() == 1 && m.freeBytes() == 1408, "Factory " + i + " leaked state");
            check(read(m, LoomGuest.EXITS) == 2 && read(m, LoomGuest.FAULTS) == 0
                    && read(m, LoomGuest.RESULT) == i, "Factory " + i + " timing or result");
        }
    }

    private void kernelFault() {
        byte[] code = L100Assembler.assemble("ADDI r1,r0,2\nADDI r2,r0,1\nHOST 5\nYIELD");
        Machine m = new Machine(code, 2048, 1, 640);
        m.admit(answer);
        check(m.tickBudget(32, 0) == 4 && m.fault == Cpu.PRIV && m.kernel.pc == 12, "Kernel fault PC");
        check(m.pending() == 0 && m.taskCount() == 0 && m.freeBytes() == 1408, "Fault teardown");
        check(m.tickBudget(32, 8) == 0 && m.kernel.pc == 12, "Fault resumed");
        reject(m, answer, "IFN-1203");
    }

    public static void main(String[] args) throws IOException {
        L100ToolChecks.check();
        LoomMemoryChecks.check();
        LoomStringChecks.check();
        LoomCollectionChecks.check();
        LoomSeedChecks.check();
        GuestFileChecks.check(GuestDisk.mount(Path.of(args[0])));
        GuestMpmChecks.check(GuestDisk.mount(Path.of(args[0])));
        GuestAssemblerChecks.run(Path.of(args[0]), Path.of("experiments/loomvm/toolchain"));
        var test = new LoomGuestChecks(Path.of(args[0]));
        for (int grant = 1; grant <= 256; grant++) test.startup(grant);
        test.devices();
        test.isolation();
        test.scheduler();
        test.factories();
        test.kernelFault();
        GuestTerminalChecks.check(Path.of(args[0]));
        System.out.println("LoomOS guest passed 256 grants, device, isolation, fault and 64-machine / 128-task checks");
    }
}
