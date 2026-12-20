import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

public final class Main {
    private static final HexFormat HEX = HexFormat.of();

    private static String reason(int event) {
        return switch (event) {
            case Cpu.BUDGET -> "budget";
            case Cpu.FETCH -> "FETCH";
            case Cpu.ILLEGAL -> "ILLEGAL";
            case Cpu.PRIV -> "PRIV";
            case Cpu.DIV_ZERO -> "DIV_ZERO";
            case Cpu.BOUNDS -> "BOUNDS";
            case Cpu.ALIGN -> "ALIGN";
            case Cpu.SVC -> "svc";
            case Cpu.YIELD -> "yield";
            case Cpu.RUN -> "run";
            case Cpu.WAIT -> "wait";
            case Cpu.HOST -> "host";
            default -> throw new AssertionError(event);
        };
    }

    private static void context(StringBuilder out, Cpu cpu) {
        if (cpu == null) {
            out.append("0:-:-");
            return;
        }
        out.append(cpu.pc).append(':');
        for (int i = 0; i < cpu.r.length; i++) {
            if (i > 0) out.append(',');
            out.append(cpu.r[i]);
        }
        HEX.formatHex(out.append(':'), cpu.ram);
    }

    private static String cpu(String[] args) {
        Cpu cpu = new Cpu(HEX.parseHex(args[2]), args[1].equals("K"));
        String[] regs = args[3].split(",");
        for (int i = 1; i < cpu.r.length; i++) cpu.r[i] = Long.parseLong(regs[i]);
        var out = new StringBuilder();
        for (String grant : args[4].split(",")) {
            int event = cpu.run(Integer.parseInt(grant));
            if (!out.isEmpty()) out.append(' ');
            out.append(reason(event)).append(':').append(cpu.detail).append(':').append(cpu.spent).append(':');
            context(out, cpu);
            if (event != Cpu.BUDGET) break;
        }
        return out.toString();
    }

    private static String vm(String[] args) {
        Machine m = new Machine(HEX.parseHex(args[1]), HEX.parseHex(args[2]));
        var out = new StringBuilder();
        for (String tick : args[3].split(",")) {
            String[] inputs = tick.split("/");
            m.tick(Integer.parseInt(inputs[0]), Integer.parseInt(inputs[1]), Integer.parseInt(inputs[2]),
                    inputs.length == 4 ? Integer.parseInt(inputs[3]) : 0);
            var view = m.replayView();
            if (!out.isEmpty()) out.append(' ');
            out.append(m.fault != 0 ? reason(m.fault) : m.quantum > 0 ? "U" : "K")
                    .append(':').append(m.spent).append(':').append(view.irq()).append(':').append(m.sleep ? 1 : 0)
                    .append(':').append(m.quantum).append(':').append(view.state()).append(':');
            context(out, m.kernel);
            context(out.append(':'), view.user());
            out.append(':').append(view.pending()).append(':');
            if (m.log.isEmpty()) out.append('-');
            for (byte[] line : m.log) {
                if (out.charAt(out.length() - 1) != ':') out.append(',');
                HEX.formatHex(out, line);
            }
            if (m.fault != 0) break;
        }
        return out.toString();
    }

    private static long execute(Cpu[] machines, int rounds, int grant) {
        long spent = 0;
        for (int round = 0; round < rounds; round++) {
            for (Cpu cpu : machines) {
                int event = cpu.run(grant);
                if (event != Cpu.BUDGET) throw new IllegalArgumentException("Benchmark stopped at " + reason(event));
                spent += cpu.spent;
            }
        }
        return spent;
    }

    private static String bench(String[] args) throws InterruptedException {
        byte[] code = HEX.parseHex(args[1]);
        int count = Integer.parseInt(args[2]), threads = Integer.parseInt(args[3]);
        int rounds = Integer.parseInt(args[4]), grant = Integer.parseInt(args[5]);
        if (threads < 1 || count < 1 || count % threads != 0 || rounds < 1 || grant < 1 || grant > 256)
            throw new IllegalArgumentException("Invalid benchmark dimensions");
        Cpu[][] groups = new Cpu[threads][count / threads];
        Cpu image = new Cpu(code, false);
        for (Cpu[] group : groups)
            for (int i = 0; i < group.length; i++) group[i] = new Cpu(image);

        long[] totals = new long[threads];
        long elapsed;
        if (threads == 1) {
            long start = System.nanoTime();
            totals[0] = execute(groups[0], rounds, grant);
            elapsed = System.nanoTime() - start;
        } else {
            var ready = new CountDownLatch(threads);
            var begin = new CountDownLatch(1);
            var done = new CountDownLatch(threads);
            var failure = new AtomicReference<Throwable>();
            for (int i = 0; i < threads; i++) {
                int index = i;
                Thread.ofPlatform().start(() -> {
                    ready.countDown();
                    try {
                        begin.await();
                        totals[index] = execute(groups[index], rounds, grant);
                    } catch (Throwable e) {
                        failure.compareAndSet(null, e);
                    } finally {
                        done.countDown();
                    }
                });
            }
            ready.await();
            long start = System.nanoTime();
            begin.countDown();
            done.await();
            elapsed = System.nanoTime() - start;
            if (failure.get() != null) throw new IllegalStateException(failure.get());
        }
        long spent = 0, digest = 0;
        for (long total : totals) spent += total;
        for (Cpu[] group : groups) for (Cpu cpu : group) digest += cpu.digest();
        return elapsed + " " + spent + " " + digest;
    }

    public static void main(String[] ignored) throws Exception {
        var input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.US_ASCII));
        for (String line; (line = input.readLine()) != null;) {
            String[] args = line.split(" ");
            System.out.println(switch (args[0]) {
                case "cpu" -> cpu(args);
                case "vm" -> vm(args);
                case "bench" -> bench(args);
                default -> throw new IllegalArgumentException("Unknown command " + args[0]);
            });
            System.out.flush();
        }
    }
}
