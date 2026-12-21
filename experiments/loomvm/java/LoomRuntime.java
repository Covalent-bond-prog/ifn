import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

final class LoomRuntime {
    private LoomRuntime() {}

    static String load(String name) {
        String relative = "stdlib/" + name + ".asm";
        boolean installed = LoomRuntime.class.getPackageName().equals("com.covalent.ifn.loom.k0");
        try (var input = LoomRuntime.class.getResourceAsStream((installed ? "/loom-k0/" : "/") + relative)) {
            if (input != null) return new String(input.readAllBytes(), StandardCharsets.UTF_8);
            if (installed) throw new IOException("Missing bundled runtime");
            Path path = Path.of("experiments/loomvm", relative);
            return Files.readString(Files.isRegularFile(path) ? path : Path.of(relative));
        } catch (IOException failure) {
            throw new UncheckedIOException("Missing LoomScript runtime " + name, failure);
        }
    }
}
