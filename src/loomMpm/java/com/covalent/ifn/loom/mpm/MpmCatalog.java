package com.covalent.ifn.loom.mpm;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record MpmCatalog(List<Library> libraries) {
    public MpmCatalog {
        libraries = List.copyOf(libraries);
    }

    public MpmCatalog(List<Library> libraries, Access access) {
        this(libraries.stream().map(lib -> new Library(lib.id(), lib.version(), lib.description(), lib.environment(),
                lib.exports().stream().map(f -> f.guarded(access)).toList())).toList());
    }

    public record Library(String id, String version, String description, Map<String, String> environment,
                          List<Export> exports) {
        public Library {
            environment = Map.copyOf(environment);
            exports = List.copyOf(exports);
        }
    }

    public record Export(String name, String help, int arity, int cost, boolean root, boolean tool, Handler handler) {
        public Export {
            if (cost < 1 || arity < 0) throw new IllegalArgumentException("E_MPM_FORMAT");
            Objects.requireNonNull(handler);
        }

        private Export guarded(Access access) {
            Objects.requireNonNull(access);
            return new Export(name, help, arity, cost, root, tool, (files, args) -> {
                access.check(root);
                if (args.size() != arity) throw new IOException("E_ARITY");
                return handler.invoke(files, List.copyOf(args));
            });
        }
    }

    @FunctionalInterface
    public interface Access {
        void check(boolean rootRequired) throws IOException;
    }

    @FunctionalInterface
    public interface Handler {
        String invoke(GitHistory.Files files, List<String> args) throws IOException;
    }

    public static List<String> arguments(String input) throws IOException {
        var result = new ArrayList<String>();
        var word = new StringBuilder();
        char quote = 0;
        boolean started = false;
        for (char c : input.toCharArray()) {
            if (quote != 0) {
                if (c == quote) quote = 0;
                else word.append(c);
            } else if (c == '"' || c == '\'') {
                quote = c;
                started = true;
            } else if (Character.isWhitespace(c)) {
                if (started) { result.add(word.toString()); word.setLength(0); started = false; }
            } else { word.append(c); started = true; }
        }
        if (quote != 0) throw new IOException("E_MPM_QUOTE");
        if (started) result.add(word.toString());
        return List.copyOf(result);
    }
}
