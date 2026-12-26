package com.covalent.ifn.loom;

import java.util.Map;

public final class ParityRuntime implements LoomScript.Runtime {
    private final StringBuilder output = new StringBuilder();
    private int steps;

    public static String execute(String source, int dataBytes) {
        var runtime = new ParityRuntime();
        new LoomScript(source).run(runtime, Map.of("vm", new ScriptMemory(dataBytes, () -> 0)));
        return runtime.output.toString();
    }

    @Override
    public void step() {
        if (++steps > 10_000) throw new AssertionError("Interpreter step limit");
    }

    @Override
    public long tick() {
        return steps;
    }

    @Override
    public void print(String text) {
        output.append(text).append('\n');
    }

    @Override
    public void allocate(int bytes) {}

    @Override
    public Object library(String name) {
        throw new AssertionError("Unexpected library " + name);
    }

    @Override
    public Object io(String op, Object from, Object to, String item, long count, long timeout) {
        throw new AssertionError("Unexpected I/O " + op);
    }
}
