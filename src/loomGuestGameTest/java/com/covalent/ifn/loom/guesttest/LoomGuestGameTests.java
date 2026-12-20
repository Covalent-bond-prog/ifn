package com.covalent.ifn.loom.guesttest;

import com.covalent.ifn.block.MemorySlotBlockEntity;
import com.covalent.ifn.loom.LoomBudget;
import com.covalent.ifn.loom.LoomFault;
import com.covalent.ifn.loom.LoomGameFactory;
import com.covalent.ifn.loom.LoomMachine;
import com.covalent.ifn.loom.LoomVolume;
import com.covalent.ifn.loom.MpmRegistry;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.registry.IfnBlocks;
import com.covalent.ifn.registry.IfnItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@GameTestHolder("ifn")
@PrefixGameTestTemplate(false)
public final class LoomGuestGameTests {
    private static final String KERNEL = "/os/kernel.lvm";
    private static final String INPUT = "/data/input.ls";
    private static final String PROGRAM = "/answer.exl";
    private static final String SOURCE = "let n = 6 * 7; print n; return n;";

    private static String resource(String path) throws IOException {
        try (var input = LoomGuestGameTests.class.getResourceAsStream("/loom-guest-test" + path)) {
            if (input == null) throw new IOException("Missing guest test resource " + path);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String read(LoomMachine factory, String path) throws IOException {
        var mount = factory.mount(path);
        var text = mount.volume().read(mount.name());
        if (text == null) throw new IOException("Missing factory file " + path);
        return text;
    }

    private static void write(LoomMachine factory, String path, String value) throws IOException {
        var mount = factory.mount(path);
        mount.volume().save(mount.name(), value);
    }

    private record Compilation(String image, long cu) {}

    private static Compilation compile(String kernel, String compiler, Map<String, String> files, int ram,
                                       GuestMpm modules) {
        try (var session = new ToolchainMachine(kernel, files, Map.of(), 256, ram, modules)) {
            var result = session.run(compiler, 100_000_000);
            if (result.exit() != 0 || !result.output().isEmpty())
                throw new IllegalStateException("Guest compiler failed " + result);
            String image = session.file("/bin/output.exl");
            L100Image.decode(image, false);
            return new Compilation(image, result.cu());
        }
    }

    private static CompletableFuture<Compilation> compileAsync(String kernel, String source, int ram) throws IOException {
        return compileAsync(kernel, source, ram, GuestMpm.LOCAL.compilerView());
    }

    private static CompletableFuture<Compilation> compileAsync(String kernel, String source, int ram,
                                                               GuestMpm modules) throws IOException {
        String compiler = resource("/lsc-3.exl");
        var files = new HashMap<String, String>();
        for (String name : List.of("/memory.asm", "/strings.asm", "/collections.asm", "/codec.asm"))
            files.put(name, resource(name));
        files.put("/input.ls", source);
        var snapshot = Map.copyOf(files);
        return CompletableFuture.supplyAsync(() -> compile(kernel, compiler, snapshot, ram, modules),
                Thread.ofVirtual().name("ifn-guest-compiler")::start);
    }

    @GameTest(template = "loom_lab", batch = "guest_single", timeoutTicks = 1800)
    public static void compileAndRun(GameTestHelper test) throws IOException {
        var factory = LoomGameFactory.build(test, test.absolutePos(new BlockPos(1, 2, 1)));
        var cards = factory.memorySlot().cardInventory();
        for (int i = 0; i < MemorySlotBlockEntity.SLOT_COUNT; i++)
            cards.setItemDirect(i, IfnItems.MEMORY_CARD_256K.get().getDefaultInstance());
        int ram = factory.memory();
        test.assertTrue(ram == Machine.DEVELOPMENT_RAM && factory.status().ready(), "Development RAM");
        factory.drive().getInternalInventory().setItemDirect(1, LoomGameFactory.formatDisk(test));
        write(factory, KERNEL, resource(KERNEL));
        write(factory, INPUT, SOURCE);
        var task = compileAsync(read(factory, KERNEL), read(factory, INPUT), ram);
        test.onEachTick(new Run(test, factory, task));
    }

    private static Machine remount(GameTestHelper test, LoomMachine factory, Compilation result) throws IOException {
        write(factory, PROGRAM, result.image());
        try {
            write(factory, PROGRAM, "A".repeat(LoomVolume.MAX_TEXT));
            test.fail("16 KiB factory disk accepted an oversized replacement");
        } catch (IOException expected) {
            test.assertTrue("ENOSPC".equals(expected.getMessage()), "Unexpected write failure " + expected);
        }
        var drives = factory.drive().getInternalInventory();
        drives.setItemDirect(1, ItemStack.EMPTY);
        var boot = drives.getStackInSlot(0).copy();
        drives.setItemDirect(0, ItemStack.EMPTY);
        test.assertTrue(factory.status().fault() == LoomFault.NO_BOOT, "Hot unplug of boot disk");
        var cards = factory.memorySlot().cardInventory();
        for (int i = 1; i < MemorySlotBlockEntity.SLOT_COUNT; i++) cards.setItemDirect(i, ItemStack.EMPTY);
        cards.setItemDirect(0, IfnItems.MEMORY_CARD_1K.get().getDefaultInstance());
        drives.setItemDirect(0, boot);
        return powerOn(test, factory, result);
    }

    private static Machine powerOn(GameTestHelper test, LoomMachine factory, Compilation result) throws IOException {
        test.assertTrue(factory.status().ready() && factory.memory() == 2048 && factory.memorySlot().ioPerTick() == 1,
                "Cold boot with a single 1 KiB card");
        String image = read(factory, PROGRAM);
        test.assertTrue(result.image().equals(image), "EXL changed after remount");
        var disk = new GuestDisk(Map.of(KERNEL, read(factory, KERNEL), PROGRAM, image), null);
        var kernel = disk.kernel();
        var machine = new Machine(kernel.code(), factory.memory(), factory.memorySlot().ioPerTick(),
                factory.usedMemory(), kernel.entry(), disk);
        machine.disableLanguageServices();
        return machine;
    }

    private static int advance(GameTestHelper test, LoomMachine factory, Machine machine) {
        var sources = factory.compute();
        test.assertTrue(factory.status().ready() && sources.total() == 2, "Missing onboard CPU");
        int grant = LoomBudget.spend(test.getLevel().getServer(), sources.selected(), 2);
        test.assertTrue(grant == 2, "Unexpected CU contention");
        int used = LoomGuest.tick(machine, grant, 0);
        test.assertTrue(used >= machine.spent && used <= grant, "Guest exceeded board budget");
        test.assertTrue(machine.fault == 0 && LoomGuest.word(machine, LoomGuest.STATUS) >= 0
                && LoomGuest.word(machine, LoomGuest.FAULTS) == 0, "Guest fault");
        return used;
    }

    private static boolean idle(Machine machine) {
        return machine.sleep && machine.pending() == 0 && machine.irq == 0;
    }

    private static final class Run implements Runnable {
        private final GameTestHelper test;
        private final LoomMachine factory;
        private final CompletableFuture<Compilation> task;
        private final StringBuilder console = new StringBuilder();
        private Machine machine;
        private int ticks, cu, free;
        private boolean launched;

        Run(GameTestHelper test, LoomMachine factory, CompletableFuture<Compilation> task) {
            this.test = test;
            this.factory = factory;
            this.task = task;
        }

        @Override public void run() {
            if (machine == null) {
                if (test.getTick() % 20 == 0) LoomGameFactory.supplyPower(factory);
                if (!task.isDone()) return;
                try { machine = remount(test, factory, task.join()); }
                catch (IOException e) { throw new IllegalStateException("Cannot remount compiled program", e); }
                free = machine.freeBytes();
            }
            ticks++;
            cu += advance(test, factory, machine);
            while (!machine.log.isEmpty())
                console.append(new String(machine.log.removeFirst(), StandardCharsets.UTF_8));
            if (!idle(machine)) return;
            test.assertTrue(machine.taskCount() == 0 && machine.freeBytes() == free, "Guest task or RAM leak");
            if (!launched) {
                test.assertTrue(LoomGuest.word(machine, LoomGuest.STATUS) == 1 && console.toString().equals("LoomOS L100 OK"),
                        "Unexpected boot banner " + console);
                launched = true;
                console.setLength(0);
                machine.input("run " + PROGRAM);
                return;
            }
            test.assertTrue(console.toString().equals("PID 1\n42\nexit 1 = 42\nloom:/$ "), "Terminal output " + console);
            test.assertTrue(LoomGuest.word(machine, LoomGuest.EXITS) == 1 && LoomGuest.word(machine, LoomGuest.RESULT) == 42
                    && LoomGuest.word(machine, LoomGuest.EXIT_HANDLE) == 1, "Wrong program exit");
            machine.stop();
            System.out.printf("IFN_GUEST_OK compiler_cu=%d exl_bytes=%d board_ticks=%d board_cu=%d exit=42%n",
                    task.join().cu(), task.join().image().length(), ticks, cu);
            test.succeed();
        }
    }

    @GameTest(template = "loom_lab", batch = "guest_mpm", timeoutTicks = 9000)
    public static void packages(GameTestHelper test) throws IOException {
        var factory = LoomGameFactory.build(test, test.absolutePos(new BlockPos(1, 2, 1)));
        factory.memorySlot().cardInventory().setItemDirect(0, IfnItems.MEMORY_CARD_16K.get().getDefaultInstance());
        var level = test.getLevel();
        var cable = factory.router().getBlockPos().offset(0, 0, 2);
        var pos = cable.south();
        level.setBlockAndUpdate(pos, IfnBlocks.DFS_CONTROLLER.get().defaultBlockState());
        level.setBlockAndUpdate(cable, IfnBlocks.FACTORY_CABLE.get().defaultBlockState());
        factory.panel().invalidateBus();
        String ip = DeviceAddress.text(factory.panel().bus().memberAt(pos).address());
        UUID owner = UUID.randomUUID();
        LoomMachine.recordOwner(level, factory.panel().machine(), owner);
        var registry = MpmRegistry.current();
        var mpm = new GuestMpm(registry.guest(factory, owner));
        var reader = new GuestMpm(registry.guest(factory, UUID.randomUUID()));
        String kernel = resource(KERNEL);
        String source = """
                import "@%d" as disk;
                import "/os/lib/mpm/html.mpm" as html;
                let ip = "%s";
                disk.write(ip, "/report", html.heading("A & B"));
                print disk.read(ip, "/report");
                return 42;
                """.formatted(registry.index().indexOf("dfs") + 1, ip);
        var task = compileAsync(kernel, source, Machine.DEVELOPMENT_RAM, mpm.compilerView());
        test.onEachTick(new Runnable() {
            private final String[] commands = {"mpm index", "dfs.write " + ip + " /report initial", "run /bin/report.ls",
                    "lsc /bin/report.ls -o /bin/report.exl", "report", "compiled", "dfs.write " + ip + " /report stolen",
                    "dfs.read " + ip + " /report"};
            private final String report = "<h1>A &amp; B</h1>";
            private final String[] expected = {"  dfs", "7", report, "OK", report, report, "E_PERM", report};
            private final StringBuilder output = new StringBuilder();
            private Machine machine;
            private int phase, free;
            private boolean booting;

            private void start(GuestMpm catalog) {
                var disk = new GuestDisk(Map.of(KERNEL, kernel, "/bin/report.ls", source,
                        "/bin/compiled.exl", task.join().image()), null, false, catalog);
                var k = disk.kernel();
                machine = new Machine(k.code(), factory.memory(), factory.memorySlot().ioPerTick(),
                        factory.usedMemory(), k.entry(), disk);
                free = machine.freeBytes();
                booting = true;
            }

            @Override public void run() {
                if (test.getTick() % 20 == 0) LoomGameFactory.supplyPower(factory);
                if (!task.isDone()) return;
                if (machine == null) start(mpm);
                advance(test, factory, machine);
                while (!machine.log.isEmpty()) output.append(new String(machine.log.removeFirst(), StandardCharsets.UTF_8));
                if (!idle(machine)) return;
                test.assertTrue(machine.taskCount() == 0 && machine.freeBytes() == free, "MPM reservation leak");
                if (!booting) {
                    test.assertTrue(output.toString().contains(expected[phase]), commands[phase] + " returned " + output);
                    if (phase == 2 || phase == 4 || phase == 5)
                        test.assertTrue(LoomGuest.word(machine, LoomGuest.RESULT) == 42, "MPM program exit");
                    if (phase == 3) machine.disableLanguageServices();
                    phase++;
                    if (phase == 6) {
                        machine.stop();
                        start(reader);
                        output.setLength(0);
                        return;
                    }
                    if (phase == commands.length) {
                        machine.stop();
                        System.out.println("IFN_GUEST_MPM_OK shell, source, seed EXL, self-hosted EXL, DFS permissions " + registry.index());
                        test.succeed();
                        return;
                    }
                }
                booting = false;
                output.setLength(0);
                machine.input(commands[phase]);
            }
        });
    }

    @GameTest(template = "loom_lab", batch = "guest_billing", timeoutTicks = 2400)
    public static void sourceAndExecutable(GameTestHelper test) throws IOException {
        var factory = LoomGameFactory.build(test, test.absolutePos(new BlockPos(1, 2, 1)));
        write(factory, KERNEL, resource(KERNEL));
        write(factory, "/calibrate.ls", "let n=0; for(let i=0;i<3;i++){n+=14;} return n;");
        var disk = new GuestDisk(Map.of(KERNEL, read(factory, KERNEL),
                "/bin/calibrate.ls", read(factory, "/calibrate.ls")), null);
        var k = disk.kernel();
        var machine = new Machine(k.code(), factory.memory(), factory.memorySlot().ioPerTick(),
                factory.usedMemory(), k.entry(), disk);
        int free = machine.freeBytes();
        test.onEachTick(new Runnable() {
            private final String[] commands = {"run /bin/calibrate.ls", "lsc /bin/calibrate.ls -o /bin/calibrate.exl",
                    "run /bin/calibrate", "calibrate"};
            private final StringBuilder output = new StringBuilder();
            private int phase;
            private long start, direct;

            @Override public void run() {
                advance(test, factory, machine);
                while (!machine.log.isEmpty()) output.append(new String(machine.log.removeFirst(), StandardCharsets.UTF_8));
                if (!idle(machine)) return;
                test.assertTrue(machine.freeBytes() == free && machine.taskCount() == 0, "Calibration process leaked");
                long used = machine.userCu() - start;
                if (phase == 0) {
                    test.assertTrue(output.toString().equals("LoomOS L100 OK"), "Calibration boot");
                } else if (phase == 2) {
                    test.assertTrue(used == 0 && output.toString().equals("OK\nloom:/$ "), "Unexpected lsc bill or output");
                    machine.disableLanguageServices();
                } else {
                    int pid = phase == 1 ? 1 : phase - 1;
                    test.assertTrue(output.toString().equals("PID " + pid + "\nexit " + pid + " = 42\nloom:/$ "),
                            "Unexpected calibration output " + output);
                    if (phase == 1) direct = used;
                    else test.assertTrue(used > 0 && direct == 2 * used, "Source/EXL charging mismatch");
                }
                if (phase == commands.length) {
                    machine.stop();
                    System.out.printf("IFN_GUEST_BILLING_OK source_user_cu=%d exl_user_cu=%d path_user_cu=%d exit=42%n",
                            direct, direct / 2, used);
                    test.succeed();
                    return;
                }
                output.setLength(0);
                start = machine.userCu();
                machine.input(commands[phase++]);
            }
        });
    }

    @GameTest(template = "loom_lab", batch = "guest_fleet", timeoutTicks = 1800)
    public static void factories(GameTestHelper test) throws IOException {
        String kernel = resource(KERNEL);
        var task = compileAsync(kernel, "return 6 * 7;", Machine.DEVELOPMENT_RAM);
        test.onEachTick(new Fleet(test, task, kernel));
    }

    private static final class Board {
        final LoomMachine factory;
        final Machine machine;
        final int free;
        int exits;
        long first, second, previous;

        Board(LoomMachine factory, Machine machine) {
            this.factory = factory;
            this.machine = machine;
            free = machine.freeBytes();
        }

        void launch(GameTestHelper test) {
            test.assertTrue(LoomGuest.word(machine, LoomGuest.STATUS) == 1 && machine.taskCount() == 0,
                    "Fleet board did not boot");
            var image = L100Image.decode(machine.fileText(PROGRAM), false);
            byte[] code = image.code();
            first = machine.admit(code, image.entry());
            second = machine.admit(code, image.entry());
            test.assertTrue(first != second && machine.taskCount() == 2 && machine.freeBytes() == 0
                    && machine.userCpu(first).ram != machine.userCpu(second).ram, "Expected two private user windows");
        }

        void checkExit(GameTestHelper test) {
            long count = LoomGuest.word(machine, LoomGuest.EXITS);
            if (count == exits) return;
            long pid = LoomGuest.word(machine, LoomGuest.EXIT_HANDLE);
            test.assertTrue(count == exits + 1 && (pid == first || pid == second) && pid != previous
                    && LoomGuest.word(machine, LoomGuest.RESULT) == 42, "Missing or incorrect native exit");
            previous = pid;
            exits++;
        }

        void shutdown(GameTestHelper test) {
            test.assertTrue(exits == 2 && machine.taskCount() == 0 && machine.freeBytes() == free,
                    "Guest failed to release task RAM");
            machine.stop();
            test.assertTrue(machine.pending() == 0 && machine.freeBytes() == factory.memory() - factory.usedMemory(),
                    "Guest retained reservations at shutdown");
            factory.memorySlot().cardInventory().setItemDirect(0, ItemStack.EMPTY);
            test.assertTrue(factory.status().fault() == LoomFault.RAM, "RAM card still present");
        }
    }

    private static final class Fleet implements Runnable {
        private final GameTestHelper test;
        private final CompletableFuture<Compilation> task;
        private final String kernel;
        private final Board[] boards = new Board[64];
        private final long[] samples = new long[1800];
        private int ticks, bootTicks, cu;

        Fleet(GameTestHelper test, CompletableFuture<Compilation> task, String kernel) {
            this.test = test;
            this.task = task;
            this.kernel = kernel;
        }

        private void prepare(Compilation result) throws IOException {
            var controllers = Collections.newSetFromMap(new IdentityHashMap<>());
            var volumes = new HashSet<UUID>();
            for (int i = 0; i < boards.length; i++) {
                var origin = test.absolutePos(new BlockPos(1 + (i % 8) * 6, 2, 1 + (i / 8) * 6));
                var factory = LoomGameFactory.build(test, origin);
                var sources = factory.compute().selected();
                test.assertTrue(sources.size() == 1 && sources.getFirst().route().equals("onboard")
                        && controllers.add(sources.getFirst().hardware()) && volumes.add(factory.status().disk()),
                        "Shared CPU or boot disk at factory " + i);
                write(factory, KERNEL, kernel);
                write(factory, PROGRAM, result.image());
                boards[i] = new Board(factory, powerOn(test, factory, result));
            }
        }

        @Override public void run() {
            if (!task.isDone()) return;
            try {
                if (boards[0] == null) {
                    prepare(task.join());
                    return;
                }
                step();
            } catch (IOException | RuntimeException | AssertionError error) {
                for (var board : boards) if (board != null) board.machine.stop();
                throw new IllegalStateException("Guest fleet at tick " + ticks, error);
            }
        }

        private void step() {
            long start = System.nanoTime();
            for (var board : boards) cu += advance(test, board.factory, board.machine);
            samples[ticks++] = System.nanoTime() - start;
            boolean done = true;
            for (var board : boards) {
                board.checkExit(test);
                done &= idle(board.machine);
            }
            if (!done) return;
            if (bootTicks == 0) {
                bootTicks = ticks;
                for (var board : boards) board.launch(test);
                return;
            }
            for (var board : boards) board.shutdown(test);
            Arrays.sort(samples, bootTicks, ticks);
            int p95 = bootTicks + (int) Math.ceil((ticks - bootTicks) * 0.95) - 1;
            System.out.printf(Locale.ROOT,
                    "IFN_GUEST_FLEET_OK factories=%d jobs=%d compiler_cu=%d board_ticks=%d boot_ticks=%d "
                            + "board_cu=%d paid_cu=%d active_p95_ms=%.4f exit=42 released=%d%n",
                    boards.length, boards.length * 2, task.join().cu(), ticks, bootTicks, cu,
                    ticks * boards.length * 2, samples[p95] / 1e6, boards.length);
            test.succeed();
        }
    }
}
