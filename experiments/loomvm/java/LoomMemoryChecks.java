import java.util.Arrays;

final class LoomMemoryChecks {
    private static final int ALLOC = 0, FREE = 8, READ = 16, WRITE = 24;
    private static final int OOB = 1, RANGE = 2, ADDRESS = 3, NO_MEMORY = 4;

    static void check() {
        byte[] code = L100Assembler.assemble("""
                JAL r14,vm_alloc
                YIELD
                JAL r14,vm_free
                YIELD
                JAL r14,vm_readU8
                YIELD
                JAL r14,vm_writeU8
                YIELD
                """ + LoomMemory.assembly());
        Cpu cpu = new Cpu(code, false, 65_408, 0);
        cpu.r[12] = cpu.base;
        for (long size : new long[]{-1, 0, 32_768, Long.MAX_VALUE})
            expect(cpu, ALLOC, size, 0, 0, NO_MEMORY);
        expect(cpu, ALLOC, 32_767, 0, 648, 0);
        expect(cpu, WRITE, 648 + 32_766, 255, 255, 0);
        expect(cpu, READ, 648 + 32_767, 0, 0, OOB);

        cpu.r[12] = 65_536;
        int a = 65_544, b = a + 16 + 8;
        expect(cpu, ALLOC, 9, 0, a, 0);
        expect(cpu, WRITE, a, 42, 42, 0);
        expect(cpu, WRITE, a + 8, 255, 255, 0);
        expect(cpu, WRITE, a + 9, 0, 0, OOB);
        expect(cpu, READ, a - 1, 0, 0, OOB);
        expect(cpu, WRITE, 40_000, 1, 0, OOB);
        expect(cpu, READ, 639, 0, 0, ADDRESS);
        expect(cpu, READ, Integer.MAX_VALUE, 0, 0, ADDRESS);
        expect(cpu, WRITE, a, 256, 0, RANGE);
        expect(cpu, WRITE, a, -1, 0, RANGE);
        expect(cpu, ALLOC, cpu.r[15] - b, 0, b, 0);
        expect(cpu, WRITE, b, 7, 7, 0);
        expect(cpu, ALLOC, 1, 0, 0, NO_MEMORY);
        expect(cpu, FREE, a + 1, 0, 0, ADDRESS);
        expect(cpu, READ, a, 0, 42, 0);
        expect(cpu, FREE, a, 0, 0, 0);
        expect(cpu, FREE, a, 0, 0, ADDRESS);
        expect(cpu, READ, a, 0, 0, OOB);
        expect(cpu, ALLOC, 3, 0, a, 0);
        expect(cpu, READ, a, 0, 0, 0);
        expect(cpu, READ, a + 3, 0, 0, OOB);
        expect(cpu, READ, b, 0, 7, 0);
        expect(cpu, READ, 648 + 32_766, 0, 255, 0);
    }

    private static void expect(Cpu cpu, int pc, long arg, long value, long result, int error) {
        long head = cpu.r[10], heap = cpu.r[12], stack = cpu.r[15];
        byte[] before = error == 0 ? null : cpu.ram.clone();
        cpu.pc = pc;
        cpu.r[1] = arg;
        cpu.r[2] = value;
        int reason = Cpu.BUDGET;
        for (int i = 0; i < 8192 && reason == Cpu.BUDGET; i++) reason = cpu.run(3);
        if (reason != Cpu.YIELD || cpu.pc != pc + 8 || cpu.r[15] != stack
                || cpu.r[1] != result || cpu.r[11] != error)
            throw new AssertionError("vm entry " + pc + " args " + arg + "," + value
                    + " stopped " + reason + " result " + cpu.r[1] + " error " + cpu.r[11]);
        if (error != 0 && (head != cpu.r[10] || heap != cpu.r[12] || !Arrays.equals(before, cpu.ram)))
            throw new AssertionError("Failed vm call changed memory at entry " + pc);
    }
}
