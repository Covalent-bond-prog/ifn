import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class LoomGuest {
    private static final VarHandle WORD = MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.LITTLE_ENDIAN);
    static final int RAM = 128, STATUS = 144, EXITS = 152, RESULT = 160, EXIT_HANDLE = 168;
    static final int FAULT = 176, FAULT_PC = 184, FAULT_HANDLE = 192, FAULTS = 200;

    static L100Image load(Path path, boolean kernel) throws IOException {
        if (Files.size(path) > 16_384) throw new IllegalArgumentException("LVM1 image too large");
        return L100Image.decode(Files.readString(path, StandardCharsets.US_ASCII), kernel);
    }

    private static void assemble(Path source, Path target, boolean kernel) throws IOException {
        String assembly = Files.readString(source);
        if (kernel) assembly += "\n" + Files.readString(source.resolveSibling("terminal.asm"))
                + "\n" + Files.readString(source.resolveSibling("process.asm"))
                + "\n" + Files.readString(source.resolveSibling("languages.asm"));
        byte[] code = L100Assembler.assemble(assembly);
        Files.createDirectories(target.toAbsolutePath().getParent());
        Files.writeString(target, L100Image.encode(code, kernel, 0), StandardCharsets.US_ASCII);
        System.out.printf("%s -> %s (%d instructions, %d B on disk)%n",
                source.getFileName(), target.getFileName(), code.length / 4, Files.size(target));
    }

    static long word(Machine m, int address) {
        return (long) WORD.get(m.kernel.ram, address - m.kernel.base);
    }

    static Machine powerOn(L100Image kernel) {
        return new Machine(kernel.code(), 2048, 1, 0, kernel.entry());
    }

    static int tick(Machine m, int grant, int edges) {
        int used = m.tickBudget(grant, edges);
        if (word(m, STATUS) < 0) m.stop();
        return used;
    }

    private static int runUntilIdle(Machine m, int start, int grant) {
        int cu = 0;
        for (int tick = start + 1; tick <= start + 10_000; tick++) {
            cu += tick(m, grant, 0);
            if (m.fault != 0) throw new IllegalStateException("Kernel fault " + m.fault + " at PC " + m.kernel.pc);
            if (word(m, STATUS) < 0) throw new IllegalStateException("Startup failure " + word(m, STATUS));
            while (!m.log.isEmpty())
                System.out.printf("[tick %d] %s%n", tick, new String(m.log.removeFirst(), StandardCharsets.UTF_8));
            if (m.sleep && m.pending() == 0 && m.taskCount() == 0 && m.irq == 0) {
                if (word(m, STATUS) != 1) throw new IllegalStateException("Kernel did not initialize");
                System.out.printf("[tick %d] WAIT, %d CU used in this phase%n", tick, cu);
                return tick;
            }
        }
        throw new IllegalStateException("Demo exceeded 10000 ticks at kernel PC " + m.kernel.pc);
    }

    private static void demo(Path root, int grant) throws IOException {
        if (grant < 1 || grant > 256) throw new IllegalArgumentException("Grant must be 1..256");
        Machine m = powerOn(load(root.resolve("os/kernel.lvm"), true));
        int tick = runUntilIdle(m, 0, grant);
        long memory = word(m, RAM), compute = word(m, RAM + 8);
        System.out.printf("RAM %d B, I/O %d, onboard %d CU/t, external %d CU/t%n",
                memory & 0xffffffffL, memory >>> 32, compute & 0xffffffffL, compute >>> 32);
        L100Image answer = load(root.resolve("bin/answer.lvm"), false);
        long id = m.admit(answer.code(), answer.entry());
        System.out.printf("Admitted task %d after idle%n", id);
        runUntilIdle(m, tick, grant);
        if (word(m, FAULTS) != 0)
            throw new IllegalStateException("Task " + word(m, FAULT_HANDLE) + " fault " + word(m, FAULT)
                    + " at PC " + word(m, FAULT_PC));
        if (word(m, RESULT) != 42 || word(m, EXIT_HANDLE) != id || word(m, EXITS) != 1)
            throw new IllegalStateException("Unexpected guest result");
        System.out.printf("Task %d exited with %d, live tasks %d, free RAM %d B%n",
                word(m, EXIT_HANDLE), word(m, RESULT), m.taskCount(), m.freeBytes());
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 3 && args[0].equals("build")) {
            Path source = Path.of(args[1]), root = Path.of(args[2]);
            assemble(source.resolve("kernel.asm"), root.resolve("os/kernel.lvm"), true);
            for (String program : new String[]{"answer", "echo", "loop"})
                assemble(source.resolve(program + ".asm"), root.resolve("bin/" + program + ".lvm"), false);
            Files.createDirectories(root.resolve("etc"));
            Files.createDirectories(root.resolve("home"));
            for (String name : GuestDisk.DEMOS) {
                String text = Files.readString(source.resolve(name)).replace("\r\n", "\n").stripTrailing();
                Files.writeString(root.resolve("home").resolve(name), text);
            }
            Files.writeString(root.resolve("etc/motd"), "Welcome to LoomOS K0. Type help to list commands.");
        } else if (args.length == 3 && args[0].equals("demo")) {
            demo(Path.of(args[1]), Integer.parseInt(args[2]));
        } else throw new IllegalArgumentException("LoomGuest build SOURCE ROOT | demo ROOT GRANT");
    }
}
