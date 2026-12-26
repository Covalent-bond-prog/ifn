final class LoomMemory {
    private static final String SOURCE = LoomRuntime.load("memory");

    private LoomMemory() {}

    static String assembly() { return SOURCE; }
}
