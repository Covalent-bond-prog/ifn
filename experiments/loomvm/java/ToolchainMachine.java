import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

final class ToolchainMachine implements AutoCloseable {
    record Result(long exit, String output, long cu, int peakBytes) {}

    private final Machine machine;
    private final int grant, initialFree;

    ToolchainMachine(String kernelImage, Map<String, String> data, Map<String, String> boot, int grant) {
        this(kernelImage, data, boot, grant, Machine.DEVELOPMENT_RAM);
    }

    ToolchainMachine(String kernelImage, Map<String, String> data, Map<String, String> boot, int grant, int ram) {
        this(kernelImage, data, boot, grant, ram, GuestMpm.LOCAL);
    }

    ToolchainMachine(String kernelImage, Map<String, String> data, Map<String, String> boot, int grant, int ram,
                     GuestMpm mpm) {
        if (grant < 1 || grant > 256) throw new IllegalArgumentException("Grant must be 1..256");
        this.grant = grant;
        var files = new HashMap<String, String>();
        if (boot != null) files.putAll(boot);
        files.put("/os/kernel.lvm", kernelImage);
        var disk = new GuestDisk(files, data, true, mpm);
        var kernel = disk.kernel();
        machine = new Machine(kernel.code(), ram, 1, 640, kernel.entry(), disk);
        initialFree = machine.freeBytes();
        machine.disableLanguageServices();
        settle();
        machine.input("");
        settle();
    }

    String file(String absolutePath) { return machine.fileText(absolutePath); }

    private boolean idle() {
        return machine.sleep && machine.pending() == 0 && machine.irq == 0;
    }

    private void settle() {
        for (int i = 0; !idle() && i < 50_000; i++) {
            LoomGuest.tick(machine, grant, 0);
            if (machine.fault != 0 || LoomGuest.word(machine, LoomGuest.STATUS) < 0) break;
        }
        if (!idle() || machine.taskCount() != 0 || machine.freeBytes() != initialFree
                || machine.fault != 0 || LoomGuest.word(machine, LoomGuest.STATUS) != 1)
            throw new AssertionError("K0 unavailable at PC " + machine.kernel.pc + ", fault " + machine.fault);
        machine.log.clear();
    }

    private static int usage(Cpu user) {
        long heap = user.r[12], sp = user.r[15];
        int top = (user.base + user.ram.length) & ~7;
        if (heap == 0) heap = user.base;
        if (sp > top || heap < user.base || heap > sp || (sp & 7) != 0) return 0;
        return (int) (heap - user.base + top - sp);
    }

    Result run(String executable, long cuLimit) {
        return run(executable, cuLimit, false);
    }

    Result run(String executable, long cuLimit, boolean cancelAtCommit) {
        var image = L100Image.decode(executable, false, true);
        long previousFaults = LoomGuest.word(machine, LoomGuest.FAULTS);
        long id = machine.admit(image.code(), image.entry());
        Cpu user = machine.userCpu(id);
        var output = new StringBuilder();
        long[] registers = new long[user.r.length];
        long cu = 0;
        int peak = 0, pc = user.pc;
        String failure;
        while (true) {
            boolean live = machine.taskCount() != 0;
            if (live) {
                pc = user.pc;
                System.arraycopy(user.r, 0, registers, 0, registers.length);
                peak = Math.max(peak, usage(user));
            }
            if (machine.fault != 0 || LoomGuest.word(machine, LoomGuest.STATUS) != 1) {
                failure = "K0 fault " + machine.fault;
                break;
            }
            if (LoomGuest.word(machine, LoomGuest.FAULTS) != previousFaults) {
                pc = (int) LoomGuest.word(machine, LoomGuest.FAULT_PC);
                failure = "user fault " + LoomGuest.word(machine, LoomGuest.FAULT);
                break;
            }
            if (idle()) {
                if (!live && machine.freeBytes() == initialFree && LoomGuest.word(machine, LoomGuest.EXIT_HANDLE) == id)
                    return new Result(LoomGuest.word(machine, LoomGuest.RESULT), output.toString(), cu, peak);
                failure = "blocked or missing exit";
                break;
            }
            if (cancelAtCommit && live && user.detail == 5 && machine.pending() != 0) {
                failure = "cancelled before commit";
                break;
            }
            if (cu >= cuLimit) {
                failure = "CU limit " + cuLimit;
                break;
            }
            boolean stdout = live && user.detail == 1;
            cu += LoomGuest.tick(machine, (int) Math.min(grant, cuLimit - cu), 0);
            while (!machine.log.isEmpty()) {
                byte[] bytes = machine.log.removeFirst();
                if (stdout) output.append(new String(bytes, StandardCharsets.UTF_8));
            }
        }
        var error = new AssertionError(failure + " after " + cu + " CU, PID " + id + ", PC " + pc
                + ", K0 PC " + machine.kernel.pc + ", state " + machine.userState(id)
                + ", pending " + machine.pending() + ", sampled registers " + Arrays.toString(registers)
                + ", stdout " + output);
        machine.revoke(id);
        try { settle(); }
        catch (AssertionError cleanup) { error.addSuppressed(cleanup); }
        throw error;
    }

    @Override public void close() { machine.stop(); }
}
