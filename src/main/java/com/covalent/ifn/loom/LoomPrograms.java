package com.covalent.ifn.loom;

import com.covalent.ifn.loom.LoomTextCommands.Program;
import com.covalent.ifn.loom.LoomTextCommands.Reader;
import java.io.IOException;
import java.util.List;

public final class LoomPrograms {
    private LoomPrograms() {}

    public static String commandFile(String name, Reader reader) throws IOException {
        if (name.endsWith(".exl")) name = name.substring(0, name.length() - 4);
        String directory = name.startsWith("/os/bin/") ? "/os/bin/" : name.startsWith("/bin/") ? "/bin/" : "";
        name = name.substring(directory.length());
        if (name.isBlank() || !name.codePoints().allMatch(c -> Character.isLetterOrDigit(c) || c == '-' || c == '_'))
            throw new IOException("E_COMMAND");
        for (String prefix : directory.isEmpty() ? List.of("/os/bin/", "/bin/") : List.of(directory)) {
            String path = prefix + name + ".exl";
            if (reader.read(path) != null) return path;
        }
        throw new IOException("E_COMMAND");
    }

    public static Program resolve(String directory, String command, List<String> words, Reader reader) throws IOException {
        if (!List.of("run", "js", "sfm", "sh", "legacy").contains(command))
            return new Program(commandFile(command, reader), words);
        if (words.isEmpty() || words.getFirst().isBlank()) throw new IOException("E_PATH");
        String name = words.getFirst();
        String path = LoomVolume.resolve(directory, name);
        if ((command.equals("js") || command.equals("sfm") || command.equals("sh")) && !path.endsWith("." + command))
            throw new IOException("E_SUFFIX");
        boolean extensionless = path.lastIndexOf('.') <= path.lastIndexOf('/');
        if (command.equals("run") && (extensionless || name.endsWith(".exl") && !name.contains("/"))
                && reader.read(path) == null) {
            if (extensionless && (name.contains("/") || reader.read(path + ".exl") != null)) path += ".exl";
            else path = commandFile(name, reader);
        }
        int start = words.size() > 1 && words.get(1).equals("--") ? 2 : 1;
        return new Program(path, words.subList(start, words.size()));
    }
}
