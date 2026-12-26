package com.covalent.ifn.loom.k0;

import java.io.IOException;
import java.util.*;

public final class ShellProgramChecks {
    private ShellProgramChecks() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void run() throws IOException {
        var program = new ShellProgram("""
                # blank
                if true && false || true; then
                  if false
                  then
                    skip
                  else
                    first
                  fi
                else
                  skip
                fi
                false && skip || second
                true || skip && third
                if false; then
                    skip
                fi
                """.replace("\n", "\r\n"));
        var labels = new ArrayList<String>();
        for (var cmd = program.next(); cmd != null; cmd = program.next()) {
            String name = cmd.stages().getFirst().getFirst();
            labels.add(name);
            program.status = name.equals("false") ? 1 : 0;
        }
        check(labels.equals(List.of("true", "false", "true", "false", "first", "false", "second", "true",
                "third", "false")) && program.status == 0, "Nested blocks and short circuiting " + labels);

        var quoted = new ShellProgram("echo '' a#b '&&' \"abc||x\"|grep '>'>>\"$1\" # skip\n");
        var step = quoted.next();
        check(step.line() == 1 && step.stages().size() == 2 && step.append() && quoted.next() == null,
                "Quoted operators and inline comments");
        var vars = new ShellProgram.Expansion(key -> switch (key) {
            case "1" -> "a'\"b || exit 9";
            case "?" -> "13";
            case "#" -> "3";
            case "MY_DIR" -> "/home/my scripts";
            default -> throw new IOException("Unexpected key " + key);
        }, 512);
        check(vars.word(step.target()).equals("a'\"b || exit 9")
                && vars.word("''").isEmpty() && vars.word("a#b").equals("a#b")
                && vars.word("'$1'\"$?/$#\"$MY_DIR/file").equals("$113/3/home/my scripts/file"),
                "No word splitting or recursive expansion");
        try {
            new ShellProgram.Expansion(key -> "工厂", 6).word("$1");
            throw new AssertionError("Expansion must count UTF-8 bytes and terminator");
        } catch (IOException e) {
            check("E_NO_MEMORY".equals(e.getMessage()), "Expansion overflow");
        }

        for (String bad : List.of("echo 'oops", "echo hi &&", "|| echo", "echo x > a > b", "echo x > a | cat",
                "echo x >>", "echo x &", "echo < x", "echo one; echo two", "if false; then\nfi",
                "if true; then\nok", "if true\nbad\nfi", "if true; then\na\nelse\nb\nelse\nc\nfi",
                "then", "else", "fi", "if true; then\n".repeat(17) + "yes\n" + "fi\n".repeat(17),
                "true\n".repeat(257), "cat|".repeat(8) + "cat")) {
            try {
                new ShellProgram(bad);
                throw new AssertionError("Accepted " + bad);
            } catch (IOException e) {
                check(e.getMessage().startsWith("E_SH_SYNTAX line "), e.getMessage());
            }
        }
        check(new ShellProgram("echo hi\n".repeat(256)).next() != null, "256 instructions");
        check(new ShellProgram("cat|".repeat(7) + "cat").next().stages().size() == 8, "Eight programs");
        System.out.println("LoomShell syntax, expansion bounds and conditional flow passed");
    }
}
