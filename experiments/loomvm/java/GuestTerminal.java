import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

public final class GuestTerminal {
    private static final int DISCONNECT = 216;
    private final Machine machine;
    private final int grant, maxTicks, maxOutput;
    private boolean afterCarriageReturn;
    int ticks, cpu, devices;

    GuestTerminal(GuestDisk disk, int grant) {
        this(disk, grant, disk.development() ? Machine.DEVELOPMENT_RAM : 2048);
    }

    GuestTerminal(GuestDisk disk, int grant, int ram) {
        if (grant < 1 || grant > 256) throw new IllegalArgumentException("Grant must be 1..256");
        this.grant = grant;
        maxTicks = disk.development() ? 200_000 : 50_000;
        maxOutput = disk.development() ? 131_072 : 32_768;
        L100Image kernel = disk.kernel();
        machine = new Machine(kernel.code(), ram, 1, 640, kernel.entry(), disk);
    }

    String boot() {
        String banner = drain(false);
        if (LoomGuest.word(machine, LoomGuest.STATUS) != 1) throw new IllegalStateException("K0 not ready");
        return banner + "\n" + send("");
    }

    String send(String input) {
        if (machine.frameEnded) Machine.encodeLine(input);
        String background = machine.frameEnded ? drain(true) : "";
        machine.input(input);
        return background + drain(false);
    }

    private String drain(boolean background) {
        var output = new StringBuilder();
        int remaining = 128;
        for (int count = 0; count < maxTicks; count++) {
            int used = LoomGuest.tick(machine, background ? Math.min(remaining, grant) : grant, 0);
            ticks++;
            cpu += machine.spent;
            devices += used - machine.spent;
            if (machine.fault != 0 || LoomGuest.word(machine, LoomGuest.STATUS) < 0)
                throw new IllegalStateException("K0 stopped at PC " + machine.kernel.pc);
            while (!machine.log.isEmpty()) {
                String text = new String(machine.log.removeFirst(), StandardCharsets.UTF_8);
                text.codePoints().forEach(c -> {
                    if (c == '\r') output.append('\n');
                    else if (c == '\n') {
                        if (!afterCarriageReturn) output.append('\n');
                    } else output.appendCodePoint(Character.isISOControl(c) && c != '\t' ? 0xfffd : c);
                    afterCarriageReturn = c == '\r';
                });
                if (output.length() > maxOutput) throw new IllegalStateException("Terminal output limit");
            }
            if (machine.frameEnded || (machine.sleep && machine.pending() == 0 && machine.irq == 0))
                return output.toString();
            if (background && (remaining -= used) == 0) return output.toString();
        }
        throw new IllegalStateException("Terminal timeout at PC " + machine.kernel.pc);
    }

    void run(InputStream input, PrintWriter output) throws IOException {
        try {
            interact(input, output);
        } finally {
            machine.stop();
        }
    }

    private void interact(InputStream input, PrintWriter output) throws IOException {
        var reader = new BufferedInputStream(input);
        var decoder = StandardCharsets.UTF_8.newDecoder();
        byte[] buffer = new byte[Machine.LINE_BYTES + 1];
        int size = 0;
        boolean cr = false;
        output.print(boot());
        output.flush();
        reader.mark(3);
        if (reader.read() != 0xef || reader.read() != 0xbb || reader.read() != 0xbf) reader.reset();
        while (LoomGuest.word(machine, DISCONNECT) == 0) {
            int b = reader.read();
            if (b < 0 && size == 0) break;
            if (cr && b == '\n') {
                cr = false;
                continue;
            }
            cr = b == '\r';
            if (b >= 0 && !cr && b != '\n') {
                if (size < buffer.length) buffer[size++] = (byte) b;
                continue;
            }
            try {
                if (size > Machine.LINE_BYTES) throw new IllegalArgumentException("E_INPUT");
                output.print(send(decoder.decode(ByteBuffer.wrap(buffer, 0, size)).toString()));
            } catch (CharacterCodingException | IllegalArgumentException invalid) {
                output.print("E_INPUT\n");
                output.print(send(""));
            }
            output.flush();
            size = 0;
        }
        output.println();
        output.flush();
    }

    public static void main(String[] args) throws IOException {
        Path external = args.length > 2 ? Path.of(args[2]) : null;
        int ram = Integer.getInteger("loomRam", 2048);
        var terminal = new GuestTerminal(GuestDisk.mountTerminal(Path.of(args[0]), external), Integer.parseInt(args[1]), ram);
        terminal.run(System.in, new PrintWriter(System.out, true, StandardCharsets.UTF_8));
    }
}
