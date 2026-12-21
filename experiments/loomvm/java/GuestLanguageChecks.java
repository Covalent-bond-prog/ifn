import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;

final class GuestLanguageChecks {
    private static final String FULL = "RAM 2048 B | free 768 B | terminal 640 B";
    private static final String EMPTY = "label iron_ingot coal\na 64 16\nb 0 0\nc 0 0";
    private static final String MOVED = "label iron_ingot coal\na 63 16\nb 1 0\nc 0 0";

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static void command(GuestTerminal terminal, String input, String expected) {
        GuestTerminalChecks.command(terminal, input, expected);
    }
    private static void reject(Runnable action, String error) {
        try { action.run(); }
        catch (IllegalArgumentException failure) {
            require(failure.getMessage().startsWith(error), "Unexpected error " + failure);
            return;
        }
        throw new AssertionError("Missing " + error);
    }
    private static GuestTerminal terminal(GuestDisk disk, int grant) {
        var terminal = new GuestTerminal(disk, grant);
        terminal.boot();
        return terminal;
    }

    static void check(GuestDisk disk, Path root) throws IOException {
        var external = terminal(GuestDisk.mount(root, root.resolve("home/move.sfm")), 2);
        command(external, "ls /data", "move.sfm");
        command(external, "sfm /data/move.sfm", "PID 1");
        command(external, "stock", MOVED);
        command(external, "kill 1", "killed");
        for (int grant = 1; grant <= 256; grant++) {
            var t = terminal(disk, grant);
            int ticks = t.ticks, cpu = t.cpu, devices = t.devices;
            command(t, "lsc /home/hello.ls -o /bin/hello.exl", "OK");
            int compiled = t.ticks - ticks;
            command(t, "run /bin/hello.exl", "PID 1\nHello, LoomOS!\nexit 1 = 42");
            if (grant == 2 || grant == 256)
                System.out.printf("LS at %d CU/t compiled in %d ticks, ran in %d ticks (%d CPU + %d device CU total)%n",
                        grant, compiled, t.ticks - ticks - compiled, t.cpu - cpu, t.devices - devices);
            command(t, "js /home/demo.js", "PID 2\nAverage 3.5\nexit 2 = 0");
            command(t, "run /home/move.sfm", "PID 3");
            command(t, "kill 3", "killed");
            command(t, "meminfo", FULL);
        }
        executables(disk, root);
        overlay(disk);
        scripts(disk);
        nativeCode();
        nativeLimits(disk);
        GuestSourceChecks.check(disk);
        timers(disk);
        accounting(disk);
        factories(disk);
        System.out.println("LS compilation, JS slices, SFM timers, inventory and isolated sessions passed");
    }

    private static void executables(GuestDisk disk, Path root) throws IOException {
        var t = terminal(disk, 2);
        command(t, "write /home/task.ls return 21 * 2;", "OK");
        command(t, "run /home/task.ls", "PID 1\nexit 1 = 42");
        command(t, "ls /bin", "answer.lvm\necho.lvm\nloop.lvm");
        command(t, "lsc /home/task.ls -o /bin/task.exl", "OK");
        command(t, "lsc /home/task.ls -o /bin/task.lvm", "OK");
        String image = L100Image.encode(LoomCompiler.compile("return 21 * 2;"), false, 0);
        command(t, "cat /bin/task.exl", image);
        command(t, "cat /bin/task.lvm", image);
        command(t, "write /home/task.ls return 7;", "OK");
        command(t, "run /home/task.ls", "PID 2\nexit 2 = 7");
        command(t, "run /bin/task.exl", "PID 3\nexit 3 = 42");
        command(t, "run /bin/task.lvm", "PID 4\nexit 4 = 42");
        command(t, "lsc /home/task.ls -o /bin/task.exl", "OK");
        command(t, "write /home/task.ls missing++;", "OK");
        command(t, "lsc /home/task.ls -o /bin/task.exl", "E_LS line 1 unknown name");
        command(t, "run /bin/task.exl", "PID 5\nexit 5 = 7");
        command(t, "write /home/task.exl text", "E_SUFFIX");
        command(t, "lsc /home/demo.js -o /bin/task.exl", "E_SUFFIX");
        command(t, "lsc /home/hello.ls -o /bin/task.exe", "E_SUFFIX");
        command(t, "lsc /home/hello.ls -o /bin/task.exl.txt", "E_SUFFIX");
        command(t, "lsc /home/hello.ls -o /bin/sub/task.exl", "E_READONLY");
        command(t, "lsc /home/hello.ls -o /home/task.exl", "E_READONLY");
        command(t, "lsc /home/hello.ls -o /bin/../task.exl", "E_PATH");

        String kernel = disk.source("/os/kernel.lvm");
        var detached = terminal(new GuestDisk(Map.of("/os/kernel.lvm", kernel, "/bin/task.exl", image),
                Map.of("/bad.exl", "broken", "/kernel.exl", kernel)), 2);
        command(detached, "run /data/bad.exl", "IFN-1603");
        command(detached, "run /data/kernel.exl", "IFN-1603");
        command(detached, "run /bin/task.exl", "PID 1\nexit 1 = 42");
        command(detached, "lsc /home/task.ls -o /bin/task.exl", "E_READONLY");
        var legacy = terminal(GuestDisk.mount(root, root.resolve("bin/answer.lvm")), 2);
        command(legacy, "run /data/answer.lvm", "PID 1\nexit 1 = 42");
    }

    private static void overlay(GuestDisk disk) {
        var a = terminal(disk, 2);
        var b = terminal(disk, 2);
        command(a, "ls /home", "demo.js\nhello.ls\nmove.sfm");
        for (String name : GuestDisk.DEMOS) command(a, "check /home/" + name, "OK");
        command(a, "ps", "PID STATE RAM(B)");
        command(a, "stock", EMPTY);
        command(a, "check /os/kernel.lvm", "E_SUFFIX");
        command(a, "js /home/hello.ls", "E_SUFFIX");
        command(a, "sfm /home/demo.js", "E_SUFFIX");
        command(a, "lsc /home/demo.js -o /bin/out.lvm", "E_SUFFIX");
        command(a, "lsc /home/hello.ls -o /bin/echo.lvm", "E_READONLY");
        command(a, "lsc /home/hello.ls -o /os/kernel.lvm", "E_READONLY");
        command(a, "write /home/hello.ls return 1;", "E_READONLY");
        command(a, "write /home/../x.ls return 0;", "E_PATH");
        command(a, "append /home/new.ls text", "E_NOENT");
        command(a, "write /home/bad.txt text", "E_SUFFIX");
        for (String input : new String[]{"write /home/no.ls", "lsc /home/hello.ls", "lsc /a -b /b", "lsc /a -o "})
            command(a, input, "E_ARGUMENTS");
        command(a, "write /home/你好.ls let n = 6;", "OK");
        command(a, "append /home/你好.ls return n * 7;", "OK");
        command(a, "cat /home/你好.ls", "let n = 6;\nreturn n * 7;");
        command(a, "lsc /home/你好.ls -o /bin/test.lvm", "OK");
        command(a, "ls /bin", "answer.lvm\necho.lvm\nloop.lvm\ntest.lvm");
        String expected = L100Image.encode(LoomCompiler.compile("let n = 6;\nreturn n * 7;"), false, 0);
        command(a, "cat /bin/test.lvm", expected);
        command(a, "append /home/你好.ls missing++;", "OK");
        command(a, "lsc /home/你好.ls -o /bin/test.lvm", "E_LS line 3 unknown name");
        command(a, "cat /bin/test.lvm", expected);
        command(a, "run /bin/test.lvm", "PID 1\nexit 1 = 42");
        command(b, "cat /home/你好.ls", "E_NOENT");
        command(b, "run /bin/test.lvm", "E_NOENT");
        for (int i = 0; i < 16; i++) command(b, "write /home/" + i + ".ls return 0;", "OK");
        command(b, "write /home/x.ls return 1;", "E_VOLUME_SIZE");
        command(b, "write /home/0.ls return 42;", "OK");
        command(b, "run /home/0.ls", "PID 1\nexit 1 = 42");
        command(terminal(disk, 2), "cat /home/0.ls", "E_NOENT");
    }

    private static void scripts(GuestDisk disk) {
        var t = terminal(disk, 1);
        command(t, "write /home/a.js function f(n) {if (n<=1) return 1; return n*f(n-1);} console.log(f(5));", "OK");
        command(t, "run /home/a.js", "PID 1\n120\nexit 1 = 0");
        command(t, "write /home/a.js let x=0; for(let i=0;i<4;i++){if(i===2)continue; x+=i;} console.log(x,7/2);", "OK");
        command(t, "js /home/a.js", "PID 2\n4 3.5\nexit 2 = 0");
        command(t, "write /home/a.js console.log('x'+1,Math.max(-1,2),true!==1,0/0,1/0,0 || 'yes',false && readLine());", "OK");
        command(t, "js /home/a.js", "PID 3\nx1 2 true NaN Infinity yes false\nexit 3 = 0");
        command(t, "write /home/a.js function greet(){return 'Hi '+readLine();} console.log(greet());", "OK");
        command(t, "js /home/a.js", "PID 4\nstdin 4");
        command(t, "write /home/a.js while(true){}", "OK");
        command(t, "js /home/a.js", "PID 5");
        command(t, "run /home/hello.ls", "IFN-1102");
        command(t, "send 4 工厂", "Hi 工厂\nexit 4 = 0");
        command(t, "kill 5", "killed");
        command(t, "write /home/t.ls print readLine(); return 7/2;", "OK");
        command(t, "run /home/t.ls", "PID 6\nstdin 6");
        command(t, "send 6 🧶", "🧶\nexit 6 = 3");
        command(t, "write /home/a.js function f(){return f();} f();", "OK");
        command(t, "js /home/a.js", "PID 7\nfault 7 code 8 PC 4");
        command(t, "write /home/a.js let s='abc'; while(true){s+=s;}", "OK");
        command(t, "js /home/a.js", "PID 8\nfault 8 code 8 PC 20");
        command(t, "meminfo", FULL);
        command(t, "write /home/a.js console.log('ok');", "OK");
        command(t, "append /home/a.js Java.type('java.io.File');", "OK");
        command(t, "js /home/a.js", "E_JS line 2 unknown name");
        command(t, "write /home/a.sfm EVERY 20 TICKS DO", "OK");
        command(t, "append /home/a.sfm INPUT FROM a OUTPUT TO b", "OK");
        command(t, "sfm /home/a.sfm", "E_SFM line 2 expected statement or end");
        command(t, "stock", EMPTY);
        command(t, "append /home/a.sfm END", "OK");
        command(t, "sfm /home/a.sfm", "PID 9");
        command(t, "kill 9", "killed");
        command(t, "write /home/a.js let x='41'; x++; console.log(x, String(x).length, Number('3')+1, NaN===NaN);", "OK");
        command(t, "run /home/a.js", "PID 10\n42 2 4 false\nexit 10 = 0");
    }

    private static void nativeCode() {
        String wide = "🧶".repeat(29) + "x中工厂";
        String script = """
                let x = 0;
                for (let i=0; i<12; i++) {
                    if(i==2) continue;
                    if(i>4) break;
                    x+=i;
                }
                while(x>5){ x--; }
                if(x>=5 && x<10) { print x; } else { print 999; }
                print 0 && (1/0);
                print true || (1/0 == 0);
                print -9223372036854775807-1;
                print 9223372036854775807;
                yield();
                """ + "print '" + wide + "'; return 65535*65537;";
        byte[] code = LoomCompiler.compile(script);
        require(Arrays.equals(code, L100Image.decode(L100Image.encode(code, false, 0), false).code()), "U round trip");
        Cpu cpu = new Cpu(code, false);
        StringBuilder out = new StringBuilder();
        for (int n = 0; n < 2048; n++) {
            int event = cpu.run(1);
            require(cpu.spent == 1, "LS instruction price");
            if (event == Cpu.BUDGET || event == Cpu.YIELD) continue;
            require(event == Cpu.SVC, "Fault in compiled LS at " + cpu.pc);
            if (cpu.detail == 0) break;
            require(cpu.detail == 1 && cpu.r[2] <= 120, "Bad LS print");
            out.append(new String(cpu.ram, (int) cpu.r[1] - cpu.base, (int) cpu.r[2], StandardCharsets.UTF_8));
            cpu.r[1] = cpu.r[2];
        }
        require(out.toString().equals("5\n0\ntrue\n-9223372036854775808\n9223372036854775807\n" + wide + "\n")
                && cpu.r[1] == 4294967295L && cpu.detail == 0, "LS output " + out);
        byte[] large = LoomCompiler.compile("const greeting='" + "a".repeat(280) + "'; print greeting; return 42;");
        var small = new Cpu(large, false, 256, 0);
        require(small.run(50) == Cpu.SVC && small.detail == 0 && small.r[1] == -4
                && Arrays.equals(small.ram, new byte[256]), "Guard before any literal or output on small RAM");
        var expanded = new Cpu(large, false, 2048, 0);
        require(expanded.run(2000) == Cpu.SVC && expanded.detail == 1, "The same EXL runs in a larger partition");
        reject(() -> LoomCompiler.compile("const n=1; n++;"), "E_LS");
        reject(() -> LoomCompiler.compile("print 9223372036854775808;"), "E_LS");
        reject(() -> LoomCompiler.compile("print '" + "a".repeat(3100) + "';"), "E_LS image limit");
        reject(() -> new GuestJs("let x=" + "!".repeat(500) + "true;", 256), "E_JS");
        reject(() -> new GuestJs("console.log(" + "(".repeat(500) + "1);", 256), "E_JS");
        reject(() -> new GuestJs(";".repeat(2500), 256), "E_JS");
        reject(() -> new GuestJs("console.log('unterminated);", 256), "E_JS");
        reject(() -> new GuestJs("const p=1; p=3;", 256), "E_JS");
        reject(() -> new GuestJs("'bad'.slice(1,2,3);", 256), "E_JS");
        var worker = new GuestJs("""
                const command = '  LINE:OK '.trim().toLowerCase();
                const ok = command.startsWith('line') && command.endsWith('ok') && command.includes(':');
                exit(ok ? (command.slice(command.indexOf(':')+1).toUpperCase() === 'OK' ? 42 : 1) : readLine());
                """, 512);
        var jsCpu = new Cpu(512);
        require(worker.run(jsCpu, 128, 0) == Cpu.SVC && jsCpu.detail == 0 && jsCpu.r[1] == 42, "JS text and conditional branches");
    }

    private static void runSource(GuestTerminal t, String expected) {
        String out = t.send("run /home/deep.ls");
        for (int i = 0; i < 4 && !out.contains("exit "); i++) out += t.send("step");
        require(out.replace("loom:/$ ", "").equals(expected + "\n"), "Unexpected source result " + out);
    }

    private static void nativeLimits(GuestDisk disk) {
        for (String source : new String[]{
                "fn f(x){return x;} f();",
                "fn f(x){return x;} f(1); f(true);",
                "fn f(x){if(x){return [1];}} print f(0)[0];",
                "class C{constructor(n){this.x=1;if(n>0){this.x=new C(n-1);}}} new C(1);",
                "fn f(){throw \"\";} f();",
                "const a=[1,true];", "const a=[2]; a.length=7;",
                "class C{} const c=new C(); c.unknown=1;",
                "try{}", "break;", "return true;", "print " + "1+".repeat(800) + "2;",
                "print " + "!".repeat(500) + "true;", "vm.alloc(\"named\",true);"})
            reject(() -> LoomCompiler.compile(source), "E_LS");

        var t = terminal(disk, 2);
        command(t, "write /home/deep.ls return 1+(2+(3+(4+(5+(6+(7+(8+(9+(10+(11+12))))))))));", "OK");
        runSource(t, "PID 1\nexit 1 = 78");
        command(t, "write /home/deep.ls fn f(n){return f(n+1);} try{f(0);}catch(e){if(e==\"E_NO_MEMORY\")return 42;}", "OK");
        runSource(t, "PID 2\nexit 2 = 42");
        command(t, "write /home/deep.ls const a=[2]; try{a[-1]++;}finally{print a[0];}", "OK");
        runSource(t, "PID 3\n2\nE_OOB\nexit 3 = -1");
        command(t, "write /home/deep.ls try{vm.alloc(256);}catch(e){print e;}print 42;", "OK");
        runSource(t, "PID 4\nE_NO_MEMORY\n42\nexit 4 = 0");
        command(t, "write /home/deep.ls const p=vm.alloc(\"m\",4);vm.writeU32(p,4294967295);return vm.readU32(vm.address(\"m\"));", "OK");
        runSource(t, "PID 5\nexit 5 = 4294967295");
        command(t, "meminfo", FULL);
    }

    private static void timers(GuestDisk disk) {
        var a = terminal(disk, 2);
        command(a, "sfm /home/move.sfm", "PID 1");
        command(a, "stock", MOVED);
        command(a, "stock", MOVED);
        command(a, "kill 1", "killed");
        command(terminal(disk, 2), "stock", EMPTY);
        var stock = new GuestSfm.Stock(4);
        var sfm = new GuestSfm("""
                name "test" -- case insensitive
                every 1 second do
                    if a has GE 6 minecraft:coal then
                        INPUT 5 RETAIN 14 coal FROM a
                        OUTPUT RETAIN 1 coal TO b
                        OUTPUT TO c
                        FORGET
                        OUTPUT TO b
                    else
                        INPUT FROM b OUTPUT TO a
                    end
                end
                EVERY 40 TICKS DO input 1 iron_ingot from a output to c end
                """, stock, 0);
        Cpu cpu = new Cpu(256);
        require(sfm.run(cpu, 32, 19) == GuestInterpreter.TIMER && sfm.wakeAt == 20, "Early timer");
        require(sfm.run(cpu, 32, 20) == GuestInterpreter.TIMER && sfm.wakeAt == 40, "Second interval");
        require(stock.report().equals("label iron_ingot coal\na 64 14\nb 0 1\nc 0 1"), "SFM retention");
        require(sfm.run(cpu, 64, 101) == GuestInterpreter.TIMER && sfm.wakeAt == 120, "Missed period backlog");
        require(stock.report().equals("label iron_ingot coal\na 63 14\nb 0 1\nc 1 1"), "Multiple triggers");
        for (String invalid : new String[]{"every 0 ticks do end", "every 1 tick do input from x end",
                "every 1 tick do output to b top side slots 65536 end", "every redstone pulse do end", "every tick do end trailing"})
            reject(() -> new GuestSfm(invalid, stock, 0), "E_SFM");
        var split = new GuestSfm.Stock(4);
        new GuestSfm("every tick do input from a bottom side output 1 coal to each b, c top side slots 0 end", split, 0)
                .run(new Cpu(256), 64, 1);
        require(split.count(1, 1) == 1 && split.count(2, 1) == 1, "SFM multiple outputs");
        var shared = new GuestSfm.Stock(1);
        String source = "every tick do input from a output to b end";
        var first = new GuestSfm(source, shared, 0);
        var second = new GuestSfm(source, shared, 0);
        first.run(new Cpu(256), 0, 1);
        require(first.run(cpu, 4, 1) == Cpu.BUDGET && shared.report().equals(EMPTY), "Unpaid transfer");
        first.run(cpu, 1, 1);
        second.run(new Cpu(256), 32, 1);
        require(shared.report().equals(MOVED), "Shared I/O exceeded");
        var idle = terminal(disk, 256);
        command(idle, "write /home/sleep.sfm every 100 seconds do input from a output to b end", "OK");
        command(idle, "sfm /home/sleep.sfm", "PID 1");
        command(idle, "ps", "PID STATE RAM(B)\n1 TIMER 384");
        command(idle, "kill 1", "killed");
        command(idle, "meminfo", FULL);
    }

    private static void accounting(GuestDisk disk) {
        String source = "while(true){}" + " ".repeat(1024);
        String path = "/data/worker.js";
        var image = new GuestDisk(Map.of("/os/kernel.lvm", disk.source("/os/kernel.lvm")), Map.of("/worker.js", source));
        int cost = image.cost(5, path.getBytes(StandardCharsets.UTF_8));
        require(cost == 108, "Source quote");
        byte[] kernel = L100Assembler.assemble("""
                TEXT 384, "/data/worker.js"
                ADDI r1,r0,3
                ADDI r2,r0,5
                ADDI r3,r0,384
                HOST 5
                WAIT
                """);
        var machine = new Machine(kernel, 2048, 1, 640, 0, image);
        machine.tickBudget(256, 0);
        require(machine.sleep && machine.pending() == 1, "Missing script ticket");
        for (int i = 1; i < cost; i++) {
            require(machine.tickBudget(0, 0) == 0 && machine.tickBudget(1, 0) == 1
                    && machine.taskCount() == 0, "Unpaid script admission");
        }
        require(machine.tickBudget(1, 0) == 1 && machine.taskCount() == 1, "Missed script admission");
        machine.stop();
        require(machine.taskCount() == 0 && machine.pending() == 0, "Stopped VM retained script");
        var worker = new GuestJs(source, 256);
        Cpu cpu = new Cpu(256);
        for (int grant = 0; grant <= 256; grant++)
            require(worker.run(cpu, grant, 0) == Cpu.BUDGET && cpu.spent == grant, "JS budget " + grant);
    }

    private static void factories(GuestDisk disk) {
        GuestTerminal[] terminals = new GuestTerminal[64];
        for (int i = 0; i < terminals.length; i++) {
            var t = terminals[i] = terminal(disk, 2);
            command(t, "write /home/loop.js let i=0; while(true) { i++; }", "OK");
            command(t, "write /home/reserve.sfm every 20 ticks do input from a output retain " + (i + 1) + " to b end", "OK");
            command(t, "js /home/loop.js", "PID 1");
            command(t, "sfm /home/reserve.sfm", "PID 2");
        }
        for (int round = 0; round < 64; round++) {
            for (GuestTerminal t : terminals) require(t.send("step").equals("loom:/$ "), "Lost scheduler prompt");
        }
        for (int i = 0; i < terminals.length; i++) {
            var t = terminals[i];
            command(t, "stock", "label iron_ingot coal\na " + (63 - i) + " 16\nb " + (i + 1) + " 0\nc 0 0");
            command(t, "kill 2", "killed");
            command(t, "kill 1", "killed");
            command(t, "meminfo", FULL);
        }
        System.out.println("64 isolated factories ran 64 JS loops alongside 64 independent SFM timers");
    }
}
