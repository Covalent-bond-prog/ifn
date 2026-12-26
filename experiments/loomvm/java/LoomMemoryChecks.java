import java.util.Arrays;

final class LoomMemoryChecks {
    private static final int ALLOC = 0, FREE = 8, READ = 16, WRITE = 24;
    private static final int NAMED = 32, LOOKUP = 40, MANAGED = 48, RELEASE = 56;
    private static final int VEC_NEW = 64, VEC_FREE = 72, VEC_LEN = 80, MAP_NEW = 88, MAP_FREE = 96, MAP_LEN = 104;
    private static final int OOB = 1, RANGE = 2, ADDRESS = 3, NO_MEMORY = 4, DUPLICATE = 6;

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
                JAL r14,vm_named
                YIELD
                JAL r14,vm_address
                YIELD
                JAL r14,managed_alloc
                YIELD
                JAL r14,managed_free
                YIELD
                JAL r14,vec_new
                YIELD
                JAL r14,vec_free
                YIELD
                JAL r14,vec_length
                YIELD
                JAL r14,map_new
                YIELD
                JAL r14,map_free
                YIELD
                JAL r14,map_length
                YIELD
                """ + LoomMemory.assembly() + LoomCollections.assembly());
        Cpu cpu = new Cpu(code, false, 65_408, 0);
        cpu.r[12] = cpu.base;
        for (long size : new long[]{-1, 0, 524_289, Long.MAX_VALUE})
            expect(cpu, ALLOC, size, 0, 0, NO_MEMORY);
        expect(cpu, ALLOC, 32_768, 0, 656, 0);
        expect(cpu, WRITE, 656 + 32_767, 255, 255, 0);
        expect(cpu, READ, 656 + 32_768, 0, 0, OOB);

        cpu.r[12] = 65_536;
        int a = 65_552, b = a + 16 + 16;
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
        expect(cpu, READ, 656 + 32_767, 0, 255, 0);
        fragmentation(code);
        topGrowth(code);
        namedGap(code);
        managed(code);
    }

    private static void fragmentation(byte[] code) {
        Cpu cpu = new Cpu(code, false, 256, 0);
        cpu.r[12] = cpu.base;
        int a = 680, b = 720, c = 768;
        expect(cpu, ALLOC, 8, 0, 656, 0);
        expect(cpu, ALLOC, 17, 0, a, 0);
        expect(cpu, ALLOC, 25, 0, b, 0);
        expect(cpu, ALLOC, 9, 0, c, 0);
        expect(cpu, ALLOC, 96, 0, 800, 0);
        for (int p : new int[]{656, a, b, c, 800}) expect(cpu, WRITE, p, 123, 123, 0);
        expect(cpu, FREE, c, 0, 0, 0);
        expect(cpu, FREE, a, 0, 0, 0);
        expect(cpu, ALLOC, 25, 0, 0, NO_MEMORY);
        expect(cpu, READ, b, 0, 123, 0);
        expect(cpu, FREE, b, 0, 0, 0);
        expect(cpu, ALLOC, 105, 0, 0, NO_MEMORY);
        expect(cpu, ALLOC, 81, 0, a, 0);
        expect(cpu, ALLOC, 1, 0, 0, NO_MEMORY);
        for (int i = 0; i < 81; i++) expect(cpu, READ, a + i, 0, 0, 0);
        expect(cpu, READ, a + 81, 0, 0, OOB);
        expect(cpu, FREE, b, 0, 0, ADDRESS);
        expect(cpu, FREE, a, 0, 0, 0);
        for (int i = 0; i < 1024; i++) {
            int left = 8 * (1 + i % 3), middle = 8 * (2 + i / 3 % 3);
            int right = 72 - left - middle;
            b = a + 16 + left;
            c = b + 16 + middle;
            expect(cpu, ALLOC, left - 3, 0, a, 0);
            expect(cpu, ALLOC, middle, 0, b, 0);
            expect(cpu, ALLOC, right, 0, c, 0);
            expect(cpu, READ, c + right - 1, 0, 0, 0);
            expect(cpu, WRITE, c + right - 1, 91, 91, 0);
            expect(cpu, FREE, b, 0, 0, 0);
            expect(cpu, FREE, a, 0, 0, 0);
            expect(cpu, FREE, c, 0, 0, 0);
        }
        expect(cpu, ALLOC, 104, 0, a, 0);
        expect(cpu, READ, a + 103, 0, 0, 0);
        for (int p : new int[]{656, 800}) expect(cpu, READ, p, 0, 123, 0);
    }

    private static void topGrowth(byte[] code) {
        Cpu cpu = new Cpu(code, false, 256, 0);
        cpu.r[12] = cpu.base;
        expect(cpu, ALLOC, 48, 0, 656, 0);
        expect(cpu, ALLOC, 48, 0, 720, 0);
        expect(cpu, WRITE, 767, 42, 42, 0);
        expect(cpu, FREE, 656, 0, 0, 0);
        expect(cpu, FREE, 720, 0, 0, 0);
        expect(cpu, ALLOC, 241, 0, 0, NO_MEMORY);
        expect(cpu, ALLOC, 240, 0, 656, 0);
        expect(cpu, READ, 767, 0, 0, 0);
        if (cpu.r[12] != cpu.r[15]) throw new AssertionError("Heap did not extend to the stack limit");
    }

    private static void namedGap(byte[] code) {
        Cpu cpu = new Cpu(code, false, 256, 0);
        cpu.r[12] = cpu.base;
        expect(cpu, ALLOC, 32, 0, 656, 0);
        int gap = (int) cpu.r[12] - cpu.base, name = (int) cpu.r[12] + 8;
        byte[] string = {3, 0, 0, 0, 3, 0, 0, 0, 'a', 'b', 'c', 0, 0, 0, 0, 0};
        System.arraycopy(string, 0, cpu.ram, gap, string.length);
        cpu.r[12] += string.length;
        expect(cpu, FREE, 656, 0, 0, 0);
        long stack = cpu.r[15];
        cpu.r[15] = cpu.r[12] + 8;
        expect(cpu, ALLOC, 40, 0, 0, NO_MEMORY);
        cpu.r[15] = stack;
        expect(cpu, ALLOC, 32, 0, 656, 0);
        expect(cpu, NAMED, name, 16, 720, 0);
        expect(cpu, ALLOC, 24, 0, 752, 0);
        cpu.r[15] = cpu.r[12];
        expect(cpu, NAMED, name, 1, 0, DUPLICATE);
        expect(cpu, LOOKUP, name, 0, 720, 0);
        for (int p : new int[]{720, 656, 752}) expect(cpu, FREE, p, 0, 0, 0);
        expect(cpu, LOOKUP, name, 0, 0, ADDRESS);
        expect(cpu, ALLOC, 57, 0, 0, NO_MEMORY);
        expect(cpu, NAMED, name, 1, 720, 0);
        expect(cpu, ALLOC, 32, 0, 744, 0);
        expect(cpu, ALLOC, 32, 0, 656, 0);
        expect(cpu, LOOKUP, name, 0, 720, 0);
        expect(cpu, READ, 721, 0, 0, OOB);
        if (!Arrays.equals(string, Arrays.copyOfRange(cpu.ram, gap, gap + string.length)))
            throw new AssertionError("Coalescing crossed a live LS string");
    }

    private static void managed(byte[] code) {
        Cpu cpu = new Cpu(code, false, 512, 0);
        cpu.r[12] = cpu.base;
        int handle = 688;
        long old = 0x8000_0001_0000_0000L | handle;
        expect(cpu, ALLOC, 16, 0, 656, 0);
        expect(cpu, VEC_NEW, 4, 0, old, 0);
        expect(cpu, ALLOC, 48, 0, 768, 0);
        cpu.r[15] = cpu.r[12] + 32;
        expect(cpu, FREE, 656, 0, 0, 0);
        expect(cpu, VEC_FREE, old, 0, 0, 0);
        expect(cpu, FREE, 768, 0, 0, 0);
        expect(cpu, ALLOC, 129, 0, 0, NO_MEMORY);
        expect(cpu, ALLOC, 96, 0, 720, 0);
        expect(cpu, WRITE, handle - 4, 128, 0, OOB);
        expect(cpu, VEC_LEN, old, 0, 0, ADDRESS);
        expect(cpu, FREE, 720, 0, 0, 0);
        for (int i = 0; i < 128; i++) {
            long map = old + ((2L + 4L * i) << 32), vector = map + (2L << 32);
            expect(cpu, MAP_NEW, 3, 0, map, 0);
            expect(cpu, VEC_FREE, old, 0, 0, ADDRESS);
            expect(cpu, MAP_LEN, map, 0, 0, 0);
            expect(cpu, MAP_FREE, map, 0, 0, 0);
            expect(cpu, VEC_NEW, 4, 0, vector, 0);
            expect(cpu, MAP_FREE, map, 0, 0, ADDRESS);
            expect(cpu, VEC_FREE, old, 0, 0, ADDRESS);
            expect(cpu, VEC_LEN, vector, 0, 0, 0);
            expect(cpu, VEC_FREE, vector, 0, 0, 0);
        }
        cpu.r[10] = 0x7fff_fffe_0000_0000L | (cpu.r[10] & 0xffff_ffffL);
        expect(cpu, MANAGED, 16, 0, handle, 0);
        expect(cpu, RELEASE, handle, 0, 0, 0);
        expect(cpu, MANAGED, 16, 0, 0, NO_MEMORY);
        expect(cpu, VEC_LEN, old, 0, 0, ADDRESS);
    }

    private static void expect(Cpu cpu, int pc, long arg, long value, long result, int error) {
        long head = cpu.r[10], heap = cpu.r[12], stack = cpu.r[15];
        byte[] before = error == 0 ? null : cpu.ram.clone();
        cpu.pc = pc;
        cpu.r[1] = arg;
        cpu.r[2] = value;
        int reason = Cpu.BUDGET;
        for (int i = 0; i < 65536 && reason == Cpu.BUDGET; i++) reason = cpu.run(3);
        if (reason != Cpu.YIELD || cpu.pc != pc + 8 || cpu.r[15] != stack
                || cpu.r[1] != result || cpu.r[11] != error)
            throw new AssertionError("vm entry " + pc + " args " + arg + "," + value
                    + " stopped " + reason + " result " + cpu.r[1] + " error " + cpu.r[11]);
        if (error != 0 && (head != cpu.r[10] || heap != cpu.r[12] || !Arrays.equals(before, cpu.ram)))
            throw new AssertionError("Failed vm call changed memory at entry " + pc);
    }
}
