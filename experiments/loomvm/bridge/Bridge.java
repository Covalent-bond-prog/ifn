import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.HexFormat;

public final class Bridge {
    private static final int MACHINES = 64, STEPS = 32_768;
    private static final String[] PATHS = {"java", "jni1", "jni64"};

    private static native int reset(int count);
    private static native int append(int word);
    private static native int step(int first, int count, int grant);
    private static native int matches(int index, long digest);

    private static void prepareRust(byte[] code) {
        if (reset(MACHINES) != 0) throw new AssertionError("JNI reset");
        var words = ByteBuffer.wrap(code).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
        while (words.hasRemaining())
            if (append(words.get()) != 0) throw new AssertionError("JNI program");
    }

    private static long runJava(Cpu[] machines, int rounds, int grant) {
        long spent = 0;
        for (int r = 0; r < rounds; r++) {
            for (Cpu cpu : machines) {
                if (cpu.run(grant) != Cpu.BUDGET || cpu.spent != grant)
                    throw new AssertionError("Java CPU stopped early");
                spent += cpu.spent;
            }
        }
        return spent;
    }

    private static long runRust(int batch, int rounds, int grant) {
        long spent = 0;
        for (int r = 0; r < rounds; r++) {
            for (int i = 0; i < MACHINES; i += batch) {
                int used = step(i, batch, grant);
                if (used != grant * batch) throw new AssertionError("JNI CPU stopped early");
                spent += used;
            }
        }
        return spent;
    }

    private static void measure(byte[] code, long expected, int grant, int sample, int path) {
        int rounds = STEPS / grant;
        Cpu[] cpus = new Cpu[MACHINES];
        if (path == 0) {
            cpus[0] = new Cpu(code, false);
            for (int i = 1; i < MACHINES; i++) cpus[i] = new Cpu(cpus[0]);
        } else prepareRust(code);

        long start = System.nanoTime();
        long spent = path == 0 ? runJava(cpus, rounds, grant)
                              : runRust(path == 1 ? 1 : MACHINES, rounds, grant);
        long nanos = System.nanoTime() - start;

        if (spent != MACHINES * STEPS) throw new AssertionError("Unexpected CU");
        long digest = 0;
        for (int i = 0; i < MACHINES; i++) {
            if (path == 0 ? cpus[i].digest() != expected : matches(i, expected) != 1)
                throw new AssertionError(PATHS[path] + " digest mismatch for machine " + i);
            digest += expected;
        }
        if (sample > 0)
            System.out.println(grant + "," + rounds + "," + sample + "," + PATHS[path]
                    + "," + nanos + "," + spent + "," + digest);
    }

    public static void main(String[] args) {
        if (args.length != 2 && args.length != 4)
            throw new IllegalArgumentException("Bridge LIBRARY CODE_HEX [WARMUPS SAMPLES]");
        int warmups = args.length == 4 ? Integer.parseInt(args[2]) : 8;
        int samples = args.length == 4 ? Integer.parseInt(args[3]) : 15;
        if (warmups < 1 || samples < 1) throw new IllegalArgumentException("Positive counts required");
        byte[] code = HexFormat.of().parseHex(args[1]);
        Cpu reference = new Cpu(code, false);
        runJava(new Cpu[]{reference}, STEPS / 256, 256);
        long expected = reference.digest();
        System.load(Path.of(args[0]).toAbsolutePath().toString());
        System.out.println("grant,rounds,sample,path,nanos,spent,digest");
        for (int grant : new int[]{2, 256}) {
            for (int sample = 1 - warmups; sample <= samples; sample++) {
                for (int i = 0; i < PATHS.length; i++) {
                    int path = Math.floorMod(sample - 1 + i, PATHS.length);
                    measure(code, expected, grant, sample, path);
                }
            }
        }
    }
}
