abstract class GuestInterpreter {
    static final int TIMER = 0x40;
    static final int TYPE = 7, MEMORY = 8, OUTPUT = 9;
    long wakeAt;

    abstract int step(Cpu cpu, long now);

    final int run(Cpu cpu, int fuel, long now) {
        cpu.detail = cpu.spent = 0;
        while (cpu.spent < fuel) {
            cpu.spent++;
            int event = step(cpu, now);
            if (event != Cpu.BUDGET) return event;
        }
        return Cpu.BUDGET;
    }
}
