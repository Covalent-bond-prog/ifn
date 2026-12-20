final class LoomStrings {
    private static final String SOURCE = LoomRuntime.load("strings");

    private LoomStrings() {}

    static String assembly() { return SOURCE; }
}
