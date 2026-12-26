package com.covalent.ifn.loom.k0;

import com.covalent.ifn.loom.*;
import com.covalent.ifn.loom.LoomTextCommands.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class ShellRunner {
    record Launch(ProcessPipe pipe, Program program) {}

    private final String path;
    private final List<String> args;
    private final ScriptJobs.Job job;
    private final int sourceBytes;
    private ShellProgram code;
    private String directory;
    private int line;
    private boolean done;

    ShellRunner(String path, String source, ScriptJobs.Invocation invocation, ScriptJobs.Job job) {
        this.path = path;
        this.args = invocation.arguments();
        this.directory = invocation.directory();
        this.job = job;
        sourceBytes = source.getBytes(StandardCharsets.UTF_8).length;
    }

    void resume(long status) throws IOException {
        code.status = status;
        job.shellContext(new ScriptJobs.Invocation(directory, args), sourceBytes);
    }

    boolean loaded() { return code != null; }
    boolean done() { return done; }
    String location() { return line == 0 ? "" : " line " + line; }

    void finish() {
        job.end((code.status == 0 ? "DONE" : "FAILED") + " K0 exit=" + code.status);
    }

    private String resolve(String name) throws IOException { return LoomVolume.resolve(directory, name); }

    private final class Variables implements ShellProgram.Lookup {
        private final LoomMachine host;
        private MpmEnvironment env;
        Variables(LoomMachine host) { this.host = host; }

        @Override public String get(String key) throws IOException {
            return switch (key) {
                case "?" -> Long.toString(code.status);
                case "#" -> Integer.toString(args.size());
                case "0" -> path;
                default -> {
                    if (Character.isDigit(key.charAt(0))) {
                        int index = key.charAt(0) - '1';
                        yield index < args.size() ? args.get(index) : "";
                    }
                    if (env == null) env = new MpmEnvironment(host);
                    yield env.get(key);
                }
            };
        }
    }

    Launch step(LoomMachine host, String source) throws IOException {
        if (code == null) {
            job.shellContext(new ScriptJobs.Invocation(directory, args), sourceBytes);
            code = new ShellProgram(source);
        }
        var command = code.next();
        if (command == null) {
            done = true;
            return null;
        }
        line = command.line();
        try {
            return execute(host, command);
        } catch (IOException error) {
            recover(error);
            return null;
        }
    }

    void recover(IOException error) throws IOException {
        String message = Objects.toString(error.getMessage(), "E_SCRIPT");
        int status = switch (message.split(" ", 2)[0]) {
            case "E_COMMAND" -> 127;
            case "E_ARITY", "E_SUFFIX", "E_PIPE", "E_ENV_UNKNOWN" -> 2;
            case "E_NOENT", "E_EXIST", "E_ISDIR", "E_NOTDIR", "E_PATH", "E_NOTEMPTY", "E_CWD" -> 1;
            default -> throw error;
        };
        job.shellWrite("sh" + location() + " " + message + "\n");
        resume(status);
    }

    private Launch execute(LoomMachine host, ShellProgram.Command command) throws IOException {
        var variables = new ShellProgram.Expansion(new Variables(host), job.bytes());
        var stages = new ArrayList<Stage>();
        List<String> builtin = null;
        for (var raw : command.stages()) {
            var words = new ArrayList<String>();
            for (String word : raw) words.add(variables.word(word));
            String name = words.getFirst().toLowerCase(Locale.ROOT);
            if (LoomFileCommands.READ.contains(name) && !name.equals("tree") || LoomFileCommands.WRITE.contains(name)
                    || List.of("echo", "pwd", "cd", "test", "true", "false", "exit").contains(name)) {
                if (builtin != null || !stages.isEmpty()) throw new IOException("E_PIPE");
                words.set(0, name);
                builtin = words;
            } else {
                if (name.equals("sh") || name.equals("legacy")) throw new IOException("E_SUFFIX");
                stages.add(LoomPrograms.resolve(directory, name, words.subList(1, words.size()), job.files()::read));
            }
        }
        String target = command.target() == null ? null : resolve(variables.word(command.target()));
        if (target != null && !job.root(host)) throw new IOException("E_PERM");
        String input = "";
        if (builtin != null) {
            String name = builtin.getFirst();
            List<String> words = builtin.subList(1, builtin.size());
            if (name.equals("echo")) {
                boolean noNewline = !words.isEmpty() && words.getFirst().equals("-n");
                input = String.join(" ", words.subList(noNewline ? 1 : 0, words.size())) + (noNewline ? "" : "\n");
            } else if (name.equals("pwd")) {
                require(words.isEmpty());
                input = directory + "\n";
            } else if (LoomFileCommands.READ.contains(name)) {
                var files = new LoomFileCommands(job.files()::open, this::resolve, directory);
                input = files.run(name, words, false, true).text();
                if (!input.isEmpty() && !input.endsWith("\n")) input += "\n";
            } else {
                if (target != null || !stages.isEmpty()) throw new IOException("E_PIPE");
                resume(control(host, name, words));
                return null;
            }
        }
        if (input.getBytes(StandardCharsets.UTF_8).length > Math.min(job.bytes(), LoomVolume.MAX_TEXT))
            throw new IOException("E_OUTPUT_LIMIT");
        if (stages.isEmpty()) {
            if (target == null) job.shellWrite(input);
            else new LoomFileCommands(job.files()::open, this::resolve, directory)
                    .redirect(target, command.append(), input, job.root(host));
            resume(0);
            return null;
        }
        var pipe = new ProcessPipe(new Pipeline(stages, target, command.append()), job.files(), true);
        return new Launch(pipe, pipe.advance(job, input));
    }

    private static void require(boolean valid) throws IOException {
        if (!valid) throw new IOException("E_ARITY");
    }

    private long control(LoomMachine host, String name, List<String> words) throws IOException {
        switch (name) {
            case "true", "false" -> {
                require(words.isEmpty());
                return name.equals("true") ? 0 : 1;
            }
            case "exit" -> {
                require(words.size() <= 1);
                long status = code.status;
                if (!words.isEmpty()) {
                    try { status = Long.parseLong(words.getFirst()); }
                    catch (NumberFormatException error) { throw new IOException("E_ARITY"); }
                    require(status >= 0 && status <= 255);
                }
                done = true;
                return status;
            }
            case "cd" -> {
                require(words.size() <= 1);
                String path = words.isEmpty() ? "/" : resolve(words.getFirst());
                if (!job.files().directory(path)) throw new IOException("E_NOTDIR");
                directory = path;
            }
            case "test" -> { return test(words) ? 0 : 1; }
            default -> new LoomFileCommands(job.files()::open, this::resolve, directory)
                    .run(name, words, job.root(host), false);
        }
        return 0;
    }

    private boolean test(List<String> words) throws IOException {
        if (words.size() == 3) {
            boolean equal = words.getFirst().equals(words.getLast());
            return switch (words.get(1)) {
                case "=" -> equal;
                case "!=" -> !equal;
                default -> throw new IOException("E_ARITY");
            };
        }
        require(words.size() == 2);
        String value = words.getLast();
        return switch (words.getFirst()) {
            case "-f", "-d", "-e" -> {
                if (value.isEmpty()) yield false;
                String file = resolve(value);
                if (!job.files().mounted(file)) yield false;
                yield switch (words.getFirst()) {
                    case "-f" -> job.files().read(file) != null;
                    case "-d" -> job.files().directory(file);
                    default -> job.files().exists(file);
                };
            }
            case "-n" -> !value.isEmpty();
            case "-z" -> value.isEmpty();
            default -> throw new IOException("E_ARITY");
        };
    }
}
