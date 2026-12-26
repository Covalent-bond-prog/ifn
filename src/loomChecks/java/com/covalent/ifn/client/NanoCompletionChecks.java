package com.covalent.ifn.client;

import com.covalent.ifn.loom.EditorDeviceInfo;

import java.util.List;

public final class NanoCompletionChecks {
    private static NanoCompletion at(String source) {
        return new NanoCompletion(source, source.length());
    }

    private static List<String> candidates(String source) {
        return at(source)
                .choices(List.of("import", "if", "io"), List.of(), EditorDeviceInfo.EMPTY, false)
                .stream()
                .map(NanoCompletion.Choice::value)
                .toList();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void unicode() throws java.io.IOException {
        String source = "A🧶工厂";
        check(EditorText.boundary(source, 2, false) == 1 && EditorText.boundary(source, 2, true) == 3,
                "Arrow and delete operations skip the interior of a surrogate pair");
        check(EditorText.prefix(source, 2).equals("A") && EditorText.prefix(source, 3).equals("A🧶"),
                "Text limits never leave a high surrogate");
        check(EditorText.fits(12000, 2, "🧶", 12000) && !EditorText.fits(12000, 1, "🧶", 12000)
                && !EditorText.fits(0, 0, "\uDC00x", 512) && !EditorText.fits(0, 0, "x\uD800", 512),
                "Selection replacement budgets and malformed input");
        var typed = new EditorText.Typed();
        check(typed.accept(source.charAt(1)).isEmpty() && typed.accept(source.charAt(2)).equals("🧶"),
                "An input event pair is one insertion");
        typed.accept(source.charAt(1));
        typed.clear();
        check(typed.accept(source.charAt(2)).isEmpty() && typed.accept('中').equals("中"), "Reset pending input");

        for (String path : List.of("/home/🧶 你好.ls", "a 'quoted' file", "a \"quoted\" file", "it's \"🧶\" | a > b", "$PATH")) {
            String encoded = EditorText.shellPath(path);
            check(com.covalent.ifn.loom.mpm.MpmCatalog.arguments(encoded).equals(List.of(path)), "Shell argument " + path);
            String command = "cat " + encoded + " | head -n 1";
            var word = EditorText.word(command, 4 + encoded.length());
            check(word.start() == 4 && word.end() == 4 + encoded.length() && word.prefix().equals(path),
                    "Quoted paths stay one word " + word);
        }
        String line = "cp 'x | y' \"🧶 原件 > 1\" /data/dest";
        var word = EditorText.word(line, line.indexOf("件"));
        check(word.prefix().equals("🧶 原") && line.substring(word.start(), word.end()).equals("\"🧶 原件 > 1\""),
                "Completing mid-word preserves following arguments");
        check(EditorText.word("vim '目录 名", 9).prefix().equals("目录 名"), "Unclosed shell quote");
        check(EditorText.word("cat a|grep >🧶", 13).prefix().isEmpty(), "Caret inside the pair after redirection");
        String path = "/home/O'Brien 🧶 (\"A\").ls";
        for (char quote : new char[] {'"', '\''}) {
            String escaped = EditorText.literal(path, quote);
            String statement = "import " + quote + escaped + quote + " as x;";
            var completion = new NanoCompletion(statement, 8 + escaped.length());
            check(completion.context.mode() == NanoCompletion.Mode.PATH && completion.context.prefix().equals(path)
                    && completion.context.end() == 8 + escaped.length(), "Quoted import " + quote);
            var middle = new NanoCompletion(statement, statement.indexOf("🧶") + 1).context;
            check(middle.prefix().equals("/home/O'Brien ") && middle.end() == 8 + escaped.length(), "Entire quoted import");
        }
        String doc = "// " + "文".repeat(319) + "🧶\nfunction f() {} f";
        check(at(doc).choices(List.of(), List.of(), EditorDeviceInfo.EMPTY, false).stream()
                .anyMatch(c -> c.value().equals("f") && c.detail().endsWith("文".repeat(319))), "Safe hint truncation");
    }

    public static void main(String[] args) throws java.io.IOException {
        unicode();
        VimEditorChecks.run();
        check(candidates("i").subList(0, 3).equals(List.of("import", "if", "io")), "keyword order");
        for (String lib : List.of("@1", "/os/lib/mpm/demo.mpm")) {
            var matches = at("import \"" + lib + "\" as demo; demo.te").choices(List.of(), List.of(),
                    EditorDeviceInfo.EMPTY, false, java.util.Map.of("demo", java.util.Map.of("temperature", "Kelvin")));
            check(matches.size() == 1 && matches.getFirst().value().equals("temperature")
                    && matches.getFirst().detail().equals("Kelvin"), "MPM import completion: " + lib);
        }
        check(candidates("import \"std/device\" as d; d.bi").equals(List.of("bind", "bindAll")), "device library");
        check(candidates("import \"std/lines\" as lines; lines.fl").equals(List.of("flush")), "UTF-8 line output");
        check(candidates("import \"std/fs\" as files; files.w").equals(List.of("write")), "files");
        check(candidates("import \"std/fs\" as files; files.en").equals(List.of("entries")), "directory entries");
        check(candidates("import \"std/fs\" as files; files.m").containsAll(List.of("mkdir", "move")), "file management");
        check(candidates("import \"std/time\" as clock; clock.d").equals(List.of("day")), "clock");
        check(candidates("import \"std/process\" as ps; ps.p").equals(List.of("pid")), "process library");
        check(candidates("import \"std/process\" as ps; ps.ar").equals(List.of("argc", "argv")), "process arguments");
        check(candidates("import \"std/process\" as ps; ps.st").equals(List.of("stdin")), "process input");
        check(candidates("import \"std/process\" as ps; ps.w").equals(List.of("write")), "process output");
        check(candidates("import \"std/process\" as ps; ps.res").equals(List.of("resolve")), "process path");
        check(candidates("import \"std/ae2\" as ae; ae.po").equals(List.of("poll")), "AE2");
        check(candidates("math.m").equals(List.of("min", "max")), "math namespace");
        check(
                candidates("import \"std/transfer\" as tx; tx.c").equals(List.of("chemical")),
                "library alias");
        check(
                candidates("class Meter { read() {} } let meter = new Meter(); meter.r")
                        .equals(List.of("read")),
                "class method");
        check(candidates("let obj = {amount: 2}; obj.a").equals(List.of("amount")), "object field");
        check(
                candidates("function f(port) { return po").equals(List.of("port")),
                "function parameter");
        check(
                !candidates("function f(port) {} return po").contains("port"),
                "parameter escaped scope");
        check(candidates("// type i").isEmpty(), "comment");
        var sum =
                at("function add(a,b) { return a+b; } add")
                        .choices(List.of(), List.of(), EditorDeviceInfo.EMPTY, false)
                        .getFirst();
        check(
                sum.help().equals("addition") && sum.detail().contains("return a+b"),
                "user function return hint");
        String devices =
                "let a = bind(\"ip:192.168.0.7\").one(); let b = bind(\"ip:192.168.0.8\").one();";
        String port = devices + "let dst = b.input.side(\"west\");";
        var slot = at(port + "tx.item(a.output, dst.slot(").context;
        check(
                slot.mode() == NanoCompletion.Mode.SLOT
                        && slot.selector().equals("ip:192.168.0.8")
                        && slot.face().equals("west"),
                slot.toString());
        check(at(devices + "b.output.slot(").context.face().equals("down"), "default output face");
        check(
                at(devices + "b.input.side(\"east\")").preview.prefix().equals("east"),
                "completed face");
        check(
                at(devices
                                + "tx.chemical(a.output.side(\"up\"), b.input.side(\"down\"),"
                                + " \"mekanism:")
                        .context
                        .resource()
                        .equals("chemical"),
                "nested call argument");
        check(
                at(devices + "sq.physical(b, \"e").context.selector().equals("ip:192.168.0.8"),
                "physical direction");
        check(at("bind(").context.mode() == NanoCompletion.Mode.DEVICE, "empty device argument");
        check(
                at("let m = bind('ip:1').one(); m.input.side('east').slot(")
                        .context
                        .face()
                        .equals("east"),
                "single-quoted direction");
        check(
                at("\"" + "a".repeat(11500)).context.mode() == NanoCompletion.Mode.NONE,
                "long string");
        check(at("/* comment\ni").context.mode() == NanoCompletion.Mode.NONE, "multi-line comment");
        String partial = "math.minimum";
        var cursor = new NanoCompletion(partial, 7).context;
        check(
                cursor.start() == 5 && cursor.end() == partial.length(),
                "replace entire identifier at caret");
    }
}
