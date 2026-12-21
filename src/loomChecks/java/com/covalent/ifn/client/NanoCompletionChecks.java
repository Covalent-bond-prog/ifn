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

    public static void main(String[] args) {
        check(candidates("i").subList(0, 3).equals(List.of("import", "if", "io")), "keyword order");
        for (String lib : List.of("@1", "/os/lib/mpm/demo.mpm")) {
            var matches = at("import \"" + lib + "\" as demo; demo.te").choices(List.of(), List.of(),
                    EditorDeviceInfo.EMPTY, false, java.util.Map.of("demo", java.util.Map.of("temperature", "Kelvin")));
            check(matches.size() == 1 && matches.getFirst().value().equals("temperature")
                    && matches.getFirst().detail().equals("Kelvin"), "MPM import completion: " + lib);
        }
        check(candidates("import \"std/device\" as d; d.bi").equals(List.of("bind", "bindAll")), "device library");
        check(candidates("import \"std/fs\" as files; files.w").equals(List.of("write")), "files");
        check(candidates("import \"std/time\" as clock; clock.d").equals(List.of("day")), "clock");
        check(candidates("import \"std/process\" as ps; ps.p").equals(List.of("pid")), "process library");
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
