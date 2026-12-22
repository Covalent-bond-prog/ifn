package com.covalent.ifn.client;

import static com.covalent.ifn.client.VimEditor.Action.*;

final class VimEditorChecks {
    private static final class Buffer implements VimEditor.Buffer {
        private String text;
        private int pos;
        Buffer(String text) { this.text = text; }
        public String value() { return text; }
        public int cursor() { return pos; }
        public int characterLimit() { return 12000; }
        public void setValue(String value) {
            check(value.length() <= characterLimit() && EditorText.valid(value), "Buffer overflow or invalid UTF-16");
            text = value;
            pos = text.length();
        }
        public void moveTo(int offset) {
            check(offset == EditorText.boundary(text, offset, false), "Invalid cursor or split surrogate");
            pos = offset;
        }
        void insert(String value) {
            text = text.substring(0, pos) + value + text.substring(pos);
            pos += value.length();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    private static void type(VimEditor vim, String keys) {
        for (char c : keys.toCharArray()) vim.type(c);
    }
    private static VimEditor.Action submit(VimEditor vim, String keys, boolean dirty) {
        type(vim, keys);
        return vim.enter(dirty);
    }

    static void run() {
        var b = new Buffer("");
        var v = new VimEditor(b);
        type(v, "i");
        check(v.inserting() && b.text.isEmpty(), "Mode key must not enter the buffer");
        b.insert("工厂🧶");
        v.escape();
        check(b.pos == 2 && !v.inserting(), "Escape lands on the last code point");
        type(v, "x");
        check(b.text.equals("工厂") && b.pos == 1, "Delete a complete code point");
        type(v, "puu");
        check(b.text.equals("工厂🧶"), "Undo put and delete");
        type(v, "u");
        check(b.text.isEmpty(), "Undo entire insertion");
        v.redo();
        type(v, "A");
        var resized = new Buffer(b.text);
        resized.moveTo(b.pos);
        v.attach(resized);
        resized.insert("!");
        v.escape();
        v.redo();
        check(resized.text.equals("工厂🧶!"), "Resize preserves insert and editing clears redo");
        type(v, "o");
        resized.insert("第二行");
        v.escape();
        type(v, "u");
        check(resized.text.equals("工厂🧶!"), "Open line and inserted text undo together");

        b = new Buffer("🧶🪡a\n中🪡文\n🧶🪡z");
        v = new VimEditor(b);
        type(v, "ljj");
        check(b.pos == b.text.lastIndexOf("🪡"), "Vertical movement counts supplementary characters once");
        type(v, "ggvld");
        check(b.text.startsWith("a\n"), "Visual delete keeps complete code points");
        type(v, "u");
        check(b.text.startsWith("🧶🪡a"), "Undo keeps complete code points");
        type(v, "0/🪡");
        check(v.prompt().equals("/🪡"), "Search prompt accepts complete pairs");
        v.backspace();
        check(v.prompt().equals("/"), "Search backspace removes both halves");
        type(v, "🪡");
        v.enter(false);
        check(b.pos == 2, "Search targets a complete character");
        type(v, "/" + "a".repeat(511) + "🧶");
        check(v.prompt().length() == 512 && EditorText.valid(v.prompt()), "No partial prompt past its limit");
        v.escape();
        type(v, "/\uD800");
        v.escape();
        type(v, "/\uDC00");
        check(v.prompt().equals("/"), "Isolated surrogates cannot leak across prompts");
        v.escape();

        b = new Buffer("abc def\nx\nabc def");
        v = new VimEditor(b);
        type(v, "wjj");
        check(b.pos == 14, "Keep logical column across short lines");
        type(v, "b");
        check(b.pos == 10, "Previous word");
        type(v, "gg2yyGp");
        check(b.text.equals("abc def\nx\nabc def\nabc def\nx"), "Copy and paste multiple lines");
        type(v, "2dd");
        check(b.text.equals("abc def\nx\nabc def") && b.pos == 10, "Delete final lines");
        type(v, "ggcw");
        b.insert("new");
        v.escape();
        check(b.text.equals("new def\nx\nabc def"), "Change word keeps the space");
        type(v, "0dw");
        check(b.text.equals("def\nx\nabc def"), "Delete word includes trailing spaces");
        type(v, "uugg");
        check(submit(v, "/def", false) == NONE && b.pos == 4, "Search");
        type(v, "nnN");
        check(b.pos == 14, "Repeated search wraps and reverses");
        submit(v, "?abc", false);
        check(b.pos == 10, "Reverse search");
        submit(v, "/absent", false);
        check(b.pos == 10 && v.message().equals("no_match"), "Search misses leave cursor unchanged");
        submit(v, ":2", false);
        check(b.pos == 8, "Go to line");
        type(v, ":q!");
        v.backspace();
        check(v.enter(true) == NONE && v.message().equals("vim.unsaved"), "Dirty quit blocked");
        check(submit(v, ":q", false) == QUIT && submit(v, ":q!", true) == QUIT, "Quit and discard");
        check(submit(v, ":w", true) == WRITE && submit(v, ":wq", true) == WRITE_QUIT, "Save commands");
        check(submit(v, ":x", false) == QUIT && submit(v, ":x", true) == WRITE_QUIT, "Conditional save");
        check(submit(v, ":w other", true) == NONE && v.message().equals("vim.unknown"), "Reject unknown commands");
        type(v, ":wq");
        v.escape();
        check(!v.prompting() && v.enter(true) == NONE, "Cancel command");
        b = new Buffer("one two\nthree\nfour");
        v = new VimEditor(b);
        type(v, "ve");
        check(v.visual() && v.selectionStart() == 0 && v.selectionEnd() == 3, "Visual end is inclusive");
        type(v, "y$p");
        check(!v.visual() && b.text.startsWith("one twoone"), "Yank visual text");
        type(v, "uGVkd");
        check(!v.visual() && b.text.equals("one two"), "Backward visual line delete at EOF");
        type(v, "u0vec");
        check(v.inserting(), "Change selection enters insert");
        b.insert("middle");
        v.escape();
        check(b.text.equals("one two\nmiddle\nfour"), "Replace word via selection");
        type(v, "uV");
        v.escape();
        check(!v.visual() && b.text.equals("one two\nthree\nfour"), "Visual change grouped for undo");
        b = new Buffer("x".repeat(12000));
        v = new VimEditor(b);
        type(v, "yy999999p");
        check(v.message().equals("vim.limit") && b.text.length() == 12000, "No partial paste");
        type(v, "O");
        check(!v.inserting() && v.message().equals("vim.limit"), "No newline past limit");
    }
}
