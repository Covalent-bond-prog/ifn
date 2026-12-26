final class LoomSource {
    private final L100Assembler.Plan plan;
    private final int[] words;
    final Cpu cpu;
    private boolean prepared;

    LoomSource(L100Assembler.Plan plan, int dataBytes, boolean development) {
        this.plan = plan;
        words = new int[plan.size()];
        cpu = Cpu.forSource(words, dataBytes, development);
    }

    int run(int fuel) {
        int used = 0, event = Cpu.BUDGET;
        cpu.detail = 0;
        while (used < fuel) {
            if (!prepared) {
                used++;
                int index = cpu.pc >>> 2;
                if (index < words.length && words[index] == 0) {
                    try {
                        plan.emit(index, words);
                    } catch (IllegalArgumentException invalid) {
                        event = Cpu.ILLEGAL;
                        break;
                    }
                }
                prepared = true;
                if (used == fuel) break;
            }
            prepared = false;
            used++;
            event = cpu.run(1);
            if (event != Cpu.BUDGET) break;
        }
        cpu.spent = used;
        return event;
    }
}
