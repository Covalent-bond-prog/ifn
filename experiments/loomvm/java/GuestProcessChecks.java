import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

final class GuestProcessChecks {
    private static final String HEADER = "PID STATE RAM(B)";
    private static final String FREE = "RAM 2048 B | free 768 B | terminal 640 B";

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void command(GuestTerminal terminal, String input, String expected) {
        GuestTerminalChecks.command(terminal, input, expected);
    }

    static void check(GuestDisk image, String kernel) {
        for (int grant = 1; grant <= 256; grant++) {
            var t = new GuestTerminal(image, grant);
            t.boot();
            int start = t.ticks, cpu = t.cpu, devices = t.devices;
            command(t, "run /bin/answer.lvm", "PID 1\nexit 1 = 42");
            require(t.devices - devices == 16, "Unexpected run device cost");
            if (grant == 2 || grant == 256)
                System.out.printf("Run answer at %d CU/t in %d ticks (%d CPU + %d device CU)%n",
                        grant, t.ticks - start, t.cpu - cpu, t.devices - devices);
            command(t, "run /bin/echo.lvm", "PID 2\nstdin 2");
            command(t, "run /bin/loop.lvm", "PID 3");
            command(t, "ps", HEADER + "\n2 STDIN 384\n3 READY 384");
            command(t, "meminfo", "RAM 2048 B | free 0 B | terminal 640 B");
            command(t, "run /bin/answer.lvm", "IFN-1102");
            command(t, "send 2 你好 🧶", "你好 🧶\nexit 2 = 11");
            command(t, "ps", HEADER + "\n3 READY 384");
            command(t, "kill 3", "killed");
            command(t, "meminfo", FREE);
            command(t, "cpuinfo", "L100 | onboard 2 CU/t | external 0 CU/t");
            command(t, "run /bin/answer.lvm", "PID 4\nexit 4 = 42");
            command(t, "ps", HEADER);
        }
        routing(image);
        scheduling(image);
        programs(kernel);
        ticket(kernel);
        System.out.println("Guest processes, standard I/O, task control and RAM recovery passed at 256 grants");
    }

    private static void routing(GuestDisk image) {
        var t = new GuestTerminal(image, 2);
        t.boot();
        command(t, "run /os/kernel.lvm", "IFN-1603");
        command(t, "run /etc/motd", "IFN-1603");
        command(t, "run ../answer.lvm", "E_PATH");
        command(t, "run /bin", "E_ISDIR");
        command(t, "run /missing", "E_NOENT");
        for (String bad : new String[]{"ps!", "meminfo!", "cpuinf", "run", "run ", "killX", "sendx"})
            command(t, bad, "Unknown command. Try help.");
        command(t, "run /bin/echo.lvm", "PID 1\nstdin 1");
        command(t, "run /bin/echo.lvm", "PID 2\nstdin 2");
        for (String bad : new String[]{"0", "", "-1", "1x", "1 2", "9223372036854775808", "18446744073709551617"})
            command(t, "kill " + bad, "E_PID");
        command(t, "kill 9223372036854775807", "E_STALE");
        command(t, "send 2 kill 1", "kill 1\nexit 2 = 6");
        command(t, "send 2 again", "E_NO_READER");
        command(t, "ps", HEADER + "\n1 STDIN 384");
        command(t, "send 1", "\nexit 1 = 0");
        command(t, "run /bin/echo.lvm", "PID 3\nstdin 3");
        command(t, "kill 3", "killed");
        command(t, "kill 3", "E_STALE");
        command(t, "send 3 lost", "E_NO_READER");
        command(t, "meminfo", FREE);
        command(t, "run /bin/loop.lvm", "PID 4");
        command(t, "send 4 ignored", "E_NO_READER");
        require(t.send("exit").isEmpty(), "Exit with live CPU-bound task");
    }

    private static String line(Machine machine, String input) {
        if (input != null) machine.input(input);
        var output = new StringBuilder();
        for (int i = 0; i < 5000; i++) {
            int used = LoomGuest.tick(machine, 2, i == 30 ? 4 : 0);
            require(used <= 2 && machine.fault == 0 && LoomGuest.word(machine, LoomGuest.STATUS) >= 0, "Task budget");
            while (!machine.log.isEmpty()) output.append(new String(machine.log.removeFirst(), StandardCharsets.UTF_8));
            if (machine.frameEnded || (machine.sleep && machine.irq == 0 && machine.pending() == 0)) return output.toString();
        }
        throw new AssertionError("Missing response to " + input);
    }

    private static void scheduling(GuestDisk image) {
        var m = new Machine(image.kernel().code(), 66_560, 64, 640, 0, image);
        line(m, null);
        for (int i = 1; i <= 8; i++) {
            require(line(m, "run /bin/echo.lvm").equals("PID " + i + "\nstdin " + i + "\nloom:/$ "), "Reader " + i);
            require(m.sleep && LoomGuest.tick(m, 256, 0) == 0, "Blocked reader consumed CU");
        }
        require(line(m, "run /bin/answer.lvm").startsWith("IFN-1602\n"), "Task count limit");
        require(line(m, "ps").lines().filter(s -> s.contains(" STDIN ")).count() == 8, "Incomplete task list");
        require(line(m, "send 8 last").startsWith("last\nexit 8 = 4\n"), "Skipped reader");
        for (int i = 1; i < 8; i++) require(line(m, "kill " + i).startsWith("killed\n"), "Reader removal");
        require(m.freeBytes() == 65_280 && m.taskCount() == 0, "Reader memory leaked");
        require(line(m, "run /bin/loop.lvm").equals("PID 9\nloom:/$ "), "Background prompt");
        long before = m.userCpu(9).r[9];
        for (int i = 0; i < 128; i++) LoomGuest.tick(m, 2, 0);
        require(m.userCpu(9).r[9] > before, "Worker made no progress");
        require(line(m, "kill 9").startsWith("killed\n") && m.sleep && m.freeBytes() == 65_280, "Kill busy worker");
    }

    private static String program(String source) {
        return L100Image.encode(L100Assembler.assemble(source), false, 0);
    }

    private static void programs(String kernel) {
        var apps = new HashMap<String, String>();
        apps.put("/bad", "broken");
        apps.put("/priv", program("HOST 5"));
        apps.put("/entry", L100Image.encode(L100Assembler.assemble("HOST 8\nADDI r1,r0,-7\nSVC 0"), false, 4));
        apps.put("/min", program("ADDI r1,r0,1\nADDI r2,r0,63\nSHL r1,r1,r2\nSVC 0"));
        apps.put("/unknown", program("SVC 65535\nSVC 0"));
        apps.put("/small", program("ADDI r1,r0,895\nADDI r2,r0,1\nSVC 2\nLBU r1,r0,895\nSVC 0"));
        apps.put("/utf8", program("ADDI r1,r0,640\nADDI r2,r0,1\nADDI r3,r0,255\nSB r3,r1,0\nSVC 1\nSVC 0"));
        apps.put("/write", program("ADDI r1,r0,640\nADDI r2,r0,2\nADDI r3,r0,'OK'\nSH r3,r1,0\nSVC 1\nSVC 0"));
        apps.put("/cross", program("ADDI r1,r0,895\nADDI r2,r0,2\nSVC 1\nSVC 0"));
        apps.put("/kernel", program("ADDI r1,r0,512\nADDI r2,r0,10\nSVC 2\nSVC 0"));
        apps.put("/length", program("ADDI r1,r0,640\nADDI r2,r0,121\nSVC 2\nSVC 0"));
        apps.put("/huge", program("ADDI r1,r0,-1\nADDI r2,r0,1\nSVC 1\nSVC 0"));
        var t = new GuestTerminal(new GuestDisk(Map.of("/os/kernel.lvm", kernel), apps), 1);
        t.boot();
        command(t, "run /data/bad", "IFN-1603");
        command(t, "run /data/small", "PID 1\nstdin 1");
        command(t, "send 1 中", "E_TOO_LONG");
        command(t, "run /data/priv", "PID 2\nfault 2 code 3 PC 0");
        command(t, "send 1 A", "exit 1 = 65");
        command(t, "run /data/entry", "PID 3\nexit 3 = -7");
        command(t, "run /data/min", "PID 4\nexit 4 = -9223372036854775808");
        command(t, "run /data/write", "PID 5\nOK\nexit 5 = 2");
        int id = 6;
        for (String bad : new String[]{"unknown", "utf8", "cross", "kernel", "length", "huge"}) {
            command(t, "run /data/" + bad, "PID " + id + "\nexit " + id + " = -1");
            id++;
        }
        command(t, "meminfo", FREE);
    }

    private static void ticket(String kernel) {
        String app = program("SVC 0\n" + "NOP\n".repeat(3067));
        var disk = new GuestDisk(Map.of("/os/kernel.lvm", kernel, "/test", app), null);
        int cost = disk.launchCost("/test".getBytes(StandardCharsets.UTF_8));
        require(cost == 520, "Maximum image price");
        byte[] code = L100Assembler.assemble("""
                TEXT 384, "/test"
                ADDI r1,r0,3
                ADDI r2,r0,3
                ADDI r3,r0,384
                HOST 5
                WAIT
                ADDI r1,r0,1
                ADDI r2,r0,512
                ADDI r3,r0,1
                HOST 6
                ADDI r1,r0,1
                ADDI r2,r0,512
                ADDI r3,r0,16
                HOST 6
                """);
        var m = new Machine(code, 2048, 1, 640, 0, disk);
        var baseline = new Machine(code, 2048, 1, 640);
        baseline.tickBudget(256, 0);
        require(baseline.kernel.r[1] == 7 && baseline.pending() == 0, "Launch enabled without terminal");
        for (int call = 8; call <= 11; call++) {
            baseline = new Machine(L100Assembler.assemble("HOST " + call), 2048, 1, 0);
            baseline.tickBudget(1, 0);
            require(baseline.kernel.r[1] == 1, "Unexpected base HOST " + call);
        }
        m.tickBudget(256, 0);
        require(m.sleep && m.pending() == 1 && m.taskCount() == 0, "Premature admission");
        for (int i = 1; i < cost; i++) require(m.tickBudget(1, 0) == 1 && m.taskCount() == 0, "Partial payment");
        require(m.tickBudget(1, 0) == 1 && m.taskCount() == 1 && m.freeBytes() == 384, "Paid admission");
        m.tickBudget(4, 0);
        require(m.kernel.r[1] == 5 && m.kernel.r[2] == 16 && m.pending() == 1, "Short launch receipt");
        m.tickBudget(4, 0);
        require(m.kernel.r[1] == 0 && LoomGuest.word(m, 520) == 1 && m.pending() == 0 && m.taskCount() == 1,
                "Collect retry duplicated the process");
        var cancelled = new Machine(code, 2048, 1, 640, 0, disk);
        cancelled.tickBudget(256, 0);
        cancelled.tickBudget(256, 0);
        cancelled.stop();
        require(cancelled.tickBudget(256, 0) == 0 && cancelled.pending() == 0 && cancelled.taskCount() == 0,
                "Launch survived reset");
    }
}
