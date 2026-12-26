import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

final class GuestAssemblerChecks {
    private static final String OUTPUT = "/bin/output.exl";
    private static final long LIMIT = 12_000_000;

    static void run(Path disk, Path toolchain) throws IOException {
        String kernel = Files.readString(disk.resolve("os/kernel.lvm"));
        String module = Files.readString(toolchain.resolve("assembler.ls"));
        String las = seed(module, Files.readString(toolchain.resolve("las.ls")));
        Path root = toolchain.resolveSibling("guest");
        for (String name : List.of("answer", "echo", "loop"))
            compare(kernel, las, name, Files.readString(root.resolve(name + ".asm")));
        compare(kernel, las, "strings", LoomStrings.assembly());
        compare(kernel, las, "memory", LoomMemory.assembly());
        compare(kernel, las, "opcodes", opcodes());
        compare(kernel, las, "comment split across reads", " ".repeat(119) + "// comment\r\nNOP");
        compare(kernel, las, "colliding label hashes", "Aa:\nJAL r1,BB\nBB:\nJAL r1,Aa");
        for (String bad : List.of("LD r16,r0,0", "ADD r1,,r3", "ADDI r1,r2,-32769", "JAL r0,32768",
                "HOST -1", "SVC 65536", "WAIT 0", "JAL r0,missing", "entry:", "back:\nback:\nNOP")) {
            int line = bad.startsWith("back:") ? 3 : 2;
            try (var machine = new ToolchainMachine(kernel, Map.of("/input.asm", "NOP\n" + bad), Map.of(), 256)) {
                var result = machine.run(las, LIMIT);
                if (result.exit() != line) throw new AssertionError("Wrong diagnostic for " + bad + ": " + result);
                try {
                    machine.file(OUTPUT);
                    throw new AssertionError("Published invalid input " + bad);
                } catch (IllegalArgumentException expected) {
                    if (!"E_NOENT".equals(expected.getMessage())) throw expected;
                }
            }
        }
        link(kernel, module, las);
        prune(kernel, module, las);
        System.out.println("K0 LS assembler matched L100 images, diagnostics, relocation and independent execution");
    }

    private static String seed(String module, String wrapper) {
        var files = Map.of("/assembler.ls", module, "/las.ls", wrapper);
        byte[] code = LoomCompiler.compile(GuestDisk.development(files, null), "/las.ls");
        return L100Image.encode(code, false, 0, true);
    }

    private static void compare(String kernel, String las, String name, String source) {
        String expected = L100Image.encode(L100Assembler.assemble(source, true), false, 0, true);
        try (var machine = new ToolchainMachine(kernel, Map.of("/input.asm", source), Map.of(), 256)) {
            var result = machine.run(las, LIMIT);
            if (result.exit() != 0 || !expected.equals(machine.file(OUTPUT)))
                throw new AssertionError("Guest assembly mismatch for " + name + ": " + result);
        }
    }

    private static String opcodes() {
        var source = new StringBuilder("back:\nnop\naddi R15,r14,-32768\n");
        for (String op : "ADD SUB MUL DIV REM SLT SLTU AND OR XOR SHL SHR SAR".split(" "))
            source.append(op).append(" r1,r2,r3\n");
        for (String op : "LBU LHU LWU LD SB SH SW SD".split(" "))
            source.append(op).append(" r4,r5,+32767\n");
        return (source + """
                BEQ r1,r3,finish
                BNE r3,r1,finish
                JAL r0,finish
                JAL r14,back
                JALR r0,r14,0
                SVC 65535
                YIELD
                RUN
                WAIT
                finish:
                HOST 0
                """).stripTrailing().replace("\n", "\r\n");
    }

    private static void link(String kernel, String module, String las) {
        String linker = seed(module, """
                import "assembler.ls" as asm;
                asm.init();
                let jump = asm.emit(34, 0, 0, 0);
                asm.link("/data/library.asm");
                asm.patch(jump, asm.pc);
                asm.emit(34, 14, 0, asm.lookup("answer") - asm.pc - 1);
                asm.emit(48, 0, 0, 0);
                return asm.save("/bin/output.exl");
                """);
        var data = Map.of("/library.asm", "answer:\nADDI r1,r0,42\nJALR r0,r14,0", "/input.asm", "bad");
        try (var machine = new ToolchainMachine(kernel, data, Map.of(), 32)) {
            if (machine.run(linker, LIMIT).exit() != 0) throw new AssertionError("Link failed");
            String saved = machine.file(OUTPUT);
            if (machine.run(las, LIMIT).exit() != 1 || !saved.equals(machine.file(OUTPUT)))
                throw new AssertionError("Failed assembly replaced the previous executable");
            if (machine.run(saved, LIMIT).exit() != 42) throw new AssertionError("Linked call returned wrong value");
        }
    }

    private static void prune(String kernel, String module, String las) {
        String optimizer = seed(module, """
                import "assembler.ls" as asm;
                asm.init();
                asm.link("/data/input.asm");
                asm.prune();
                return asm.save("/bin/output.exl");
                """);
        String source = """
                JAL r0,main
                NOP
                inc:
                ADDI r1,r1,1
                JALR r0,r14,0
                NOP
                main:
                ADDI r1,r0,39
                JAL r13,helper
                again:
                JAL r14,inc
                ADDI r2,r0,42
                BNE r1,r2,again
                BEQ r1,r2,done
                ADDI r1,r0,-1
                JAL r0,done
                NOP
                helper:
                ADDI r1,r1,1
                JALR r0,r13,0
                NOP
                done:
                YIELD
                SVC 0
                NOP
                """;
        compare(kernel, las, "unpruned assembly", source);
        try (var machine = new ToolchainMachine(kernel, Map.of("/input.asm", source), Map.of(), 256)) {
            var result = machine.run(optimizer, LIMIT);
            String expected = L100Image.encode(L100Assembler.assemble(source.replace("NOP\n", "")), false, 0);
            if (result.exit() != 0 || !expected.equals(machine.file(OUTPUT)))
                throw new AssertionError("Incorrect branch relocation: " + result);
            if (machine.run(machine.file(OUTPUT), LIMIT).exit() != 42)
                throw new AssertionError("Pruned program returned the wrong value");
        }
        compare(kernel, optimizer, "indirect jump fallback", "JAL r0,1\nNOP\nJALR r0,r3,0\nNOP");
        for (String bad : List.of("JAL r0,-2", "JAL r0,32767", "NOP", "NOP\nJAL r0,missing")) {
            try (var machine = new ToolchainMachine(kernel, Map.of("/input.asm", bad), Map.of(), 256)) {
                var result = machine.run(optimizer, LIMIT);
                if (result.exit() != (bad.contains("\n") ? 2 : 1))
                    throw new AssertionError("Wrong optimizer diagnostic for " + bad + ": " + result);
            }
        }
    }
}
