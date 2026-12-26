import com.covalent.ifn.loom.mpm.MpmCatalog;
import com.covalent.ifn.loom.mpm.MpmCatalog.Export;
import java.util.*;

final class LoomUtilsChecks {
    private static Export export(String name, int inputs, MpmCatalog.Handler handler) {
        return new Export(name, name, inputs, 4, false, false, handler);
    }

    private static void check(String kernel, String image, String name, String input, String expected,
                              int exit, String... args) {
        var api = new GuestMpm(new MpmCatalog(List.of()));
        var output = new StringBuilder();
        var dirs = Map.of("/home", ".log\na\nsub/", "/home/sub", "工厂🧶");
        api.bindSystem(Map.of(
                "std/process.argc", export("argc", 0, (d,a) -> Integer.toString(args.length + 1)),
                "std/process.argv", export("argv", 1, (d,a) -> args[Integer.parseInt(a.getFirst()) - 1]),
                "std/process.cwd", export("cwd", 0, (d,a) -> "/home"),
                "std/process.resolve", export("resolve", 1, (d,a) -> "/home/" + a.getFirst()),
                "std/process.stdin", export("stdin", 0, (d,a) -> input),
                "std/process.write", export("write", 1, (d,a) -> { output.append(a.getFirst()); return ""; }),
                "std/fs.entries", export("entries", 1, (d,a) -> dirs.get(a.getFirst())),
                "std/fs.isDir", export("isDir", 1, (d,a) -> Boolean.toString(dirs.containsKey(a.getFirst()))),
                "std/fs.read", export("read", 1, (d,a) -> switch (a.getFirst()) {
                    case "/home/a b" -> "1\n2\n3";
                    case "/home/-log" -> "工厂\r";
                    case "/home/end" -> "\n🧶\n";
                    case "/home/empty" -> "";
                    default -> null;
                })));
        try (var vm = new ToolchainMachine(kernel, Map.of(), Map.of(), 137, 16384, api)) {
            var result = vm.run(image, 2_000_000);
            output.append(result.output());
            if (result.exit() != exit || !expected.contentEquals(output))
                throw new AssertionError(name + Arrays.toString(args) + " expected [" + expected + "] got [" + output + "] " + result);
        }
    }

    private static String numbered(String separator) {
        var result = new StringBuilder();
        for (int i = 1; i <= 256; i++) result.append(i).append(separator).append("abc\n");
        return result.toString();
    }

    static void verify(String kernel, String image, String name) {
        String data = "工厂🧶\r\n\nno LF";
        String boundary = "x".repeat(250) + "🧶\n";
        switch (name) {
            case "head", "tail" -> {
                boolean head = name.equals("head");
                check(kernel, image, name, "", "", 0);
                check(kernel, image, name, data, "", 0, "-n", "0");
                check(kernel, image, name, data, head ? "工厂🧶\r\n\n" : "\nno LF", 0, "-n", "2");
                check(kernel, image, name, data, head ? "1\n" : "3", 0, "-n", "1", "a b");
                check(kernel, image, name, "a\n\n🧶\n", head ? "a\n" : "🧶\n", 0, "-n", "1");
                check(kernel, image, name, data, "", 2, "-n", "-1");
            }
            case "wc" -> {
                check(kernel, image, name, "", "0 0 0\n", 0);
                check(kernel, image, name, "工厂 🧶\n", "1 2 5 12\n", 0, "-lwcm");
                check(kernel, image, name, data, "2 3 18\n", 0);
                check(kernel, image, name, "工厂\u3000报警\u2002x\u00a0y", "3\n", 0, "-w");
                check(kernel, image, name, data, "2 3\n", 0, "-w", "-l", "a b");
                check(kernel, image, name, data, "", 2, "-x");
            }
            case "tree" -> {
                check(kernel, image, name, "", "/home\n├── a\n└── sub\n    └── 工厂🧶\n", 0);
                check(kernel, image, name, "", "/home\n├── a\n└── sub\n", 0, "-L", "1");
                check(kernel, image, name, "", "/home\n└── /home/sub\n", 0, "-df");
                check(kernel, image, name, "", "/home\n├── .log\n├── a\n└── sub\n", 0, "-a", "-L", "1");
                check(kernel, image, name, "", "/home/sub\n", 0, "-L", "0", "sub");
                check(kernel, image, name, "", "", 1, "missing");
            }
            case "cat" -> {
                check(kernel, image, name, "abc\n".repeat(256), numbered("\t"), 0, "-n");
                check(kernel, image, name, boundary, "1\t" + boundary, 0, "-n");
                check(kernel, image, name, "", "", 0);
                check(kernel, image, name, data, data, 0);
                check(kernel, image, name, data, "1\t工厂🧶\r\n2\t\n3\tno LF", 0, "-n");
                check(kernel, image, name, data, "1\n2\n3", 0, "a b");
                check(kernel, image, name, data, "1\n2\n3工厂\r\n🧶\n", 0, "a b", "-log", "end");
                check(kernel, image, name, "", "1\t1\n2\t2\n3\t3工厂\r\n4\t🧶\n", 0, "-n", "a b", "-log", "empty", "end");
                check(kernel, image, name, "", "1\t工厂\r2\t工厂\r", 0, "-n", "--", "-log", "-log");
                check(kernel, image, name, "abc", "abc1\n2\n3", 0, "-", "a b");
                check(kernel, image, name, "", "", 0, "-n", "empty");
                check(kernel, image, name, "\n\n", "1\t\n2\t\n", 0, "-n");
                check(kernel, image, name, "🧶".repeat(256), "🧶".repeat(256), 0);
                check(kernel, image, name, data, "", 2, "-x");
            }
            case "uniq" -> {
                check(kernel, image, name, "a\nb\n".repeat(128), "1 a\n1 b\n".repeat(128), 0, "-c");
                check(kernel, image, name, boundary.repeat(3), "3 " + boundary, 0, "-c");
                check(kernel, image, name, "", "", 0);
                check(kernel, image, name, "\n\n", "2 \n", 0, "-c");
                check(kernel, image, name, "a\na\nb\na", "a\nb\na\n", 0);
                check(kernel, image, name, "a\na\nb\na", "2 a\n1 b\n1 a\n", 0, "-c");
                check(kernel, image, name, data, "工厂🧶\n\nno LF\n", 0);
                check(kernel, image, name, "🧶\r🧶\r\n🧶\n", "3 🧶\n", 0, "-c");
                check(kernel, image, name, "🧶\n🧵", "🧶\n🧵\n", 0, "-");
                check(kernel, image, name, "", "1\n2\n3\n", 0, "a b");
                check(kernel, image, name, "", "1 工厂\n", 0, "-c", "--", "-log");
                check(kernel, image, name, "a\n".repeat(100), "100 a\n", 0, "-c");
                check(kernel, image, name, data, "", 2, "-x");
                check(kernel, image, name, data, "", 2, "a b", "end");
            }
            case "sort" -> {
                check(kernel, image, name, "c\na\nb\n".repeat(43), "a\n".repeat(43) + "b\n".repeat(43) + "c\n".repeat(43), 0);
                check(kernel, image, name, boundary + "a\n", "a\n" + boundary, 0);
                check(kernel, image, name, "", "", 0);
                check(kernel, image, name, "\n\n", "\n", 0, "-u");
                check(kernel, image, name, "aa\na\nb\na", "a\na\naa\nb\n", 0);
                check(kernel, image, name, "b\na\nb\nz\nc", "z\nc\nb\na\n", 0, "-ru");
                check(kernel, image, name, data, "\nno LF\n工厂🧶\n", 0);
                check(kernel, image, name, "\ue000\r🧶\r\n工厂\na\n🧶\n", "a\n工厂\n🧶\n\ue000\n", 0, "-u");
                check(kernel, image, name, "🧶\n🧵", "🧶\n🧵\n", 0, "-r", "-");
                check(kernel, image, name, "", "3\n2\n1\n", 0, "-r", "a b");
                check(kernel, image, name, "", "工厂\n", 0, "--", "-log");
                check(kernel, image, name, "b\na\nc\n".repeat(24), "c\nb\na\n", 0, "-u", "-r");
                check(kernel, image, name, data, "", 2, "-x");
                check(kernel, image, name, data, "", 2, "a b", "end");
            }
            case "grep" -> {
                check(kernel, image, name, "abc\n".repeat(256), numbered(":"), 0, "-n", "b");
                check(kernel, image, name, boundary, "1:" + boundary, 0, "-n", "🧶");
                check(kernel, image, name, "", "", 1, "x");
                check(kernel, image, name, "\n\n", "2\n", 0, "-c", "");
                check(kernel, image, name, data, "1:工厂🧶\n", 0, "-nF", "厂🧶");
                check(kernel, image, name, data, "1:工厂🧶\n2:\n", 0, "-inv", "lf");
                check(kernel, image, name, "1.1\nxyZ\n", "1.1\n", 0, ".");
                check(kernel, image, name, "a\rA\r\nb\na\n", "3\n", 0, "-c", "-i", "a");
                check(kernel, image, name, "abaBAbaC\nabababa", "abaBAbaC\n", 0, "-i", "ababac", "-");
                check(kernel, image, name, "", "2:2\n", 0, "-n", "2", "a b");
                check(kernel, image, name, "-log\nlog", "-log\n", 0, "--", "-log");
                check(kernel, image, name, "a\n".repeat(100), "0\n", 1, "-vc", "a");
                check(kernel, image, name, data, "", 2, "-x");
                check(kernel, image, name, data, "", 2, "-v");
            }
            default -> throw new AssertionError("Missing utility checks for " + name);
        }
    }
}
