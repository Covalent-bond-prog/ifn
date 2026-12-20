import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

final class LoomRuntime {
    private LoomRuntime() {}

    static String load(String name) {
        String relative = "stdlib/" + name + ".asm";
        try (var input = LoomRuntime.class.getResourceAsStream("/" + relative)) {
            if (input != null) return new String(input.readAllBytes(), StandardCharsets.UTF_8);
            Path path = Path.of("experiments/loomvm", relative);
            return Files.readString(Files.isRegularFile(path) ? path : Path.of(relative));
        } catch (IOException failure) {
            throw new UncheckedIOException("Missing LoomScript runtime " + name, failure);
        }
    }
}
