package com.covalent.ifn.client;

import java.util.ArrayDeque;

final class VimEditor {
    interface Buffer {
        String value();
        int cursor();
        int characterLimit();
        void setValue(String text);
        void moveTo(int offset);
    }

    enum Action { NONE, WRITE, QUIT, WRITE_QUIT }
    private record Snapshot(String text, int cursor) {}
    private final ArrayDeque<Snapshot> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private Buffer buffer;
    private Snapshot beforeInsert;
    private final EditorText.Typed typed = new EditorText.Typed();
    private String prompt = "", lastSearch = "", register = "", operator = "";
    private boolean reverseSearch, linewise, visualLines;
    private int anchor = -1;
    private int count, column = -1;
    private String message = "";

    VimEditor(Buffer buffer) { attach(buffer); }
    void attach(Buffer buffer) {
        this.buffer = buffer;
        if (!inserting()) move(buffer.cursor());
    }

    boolean inserting() { return beforeInsert != null; }
    boolean prompting() { return !prompt.isEmpty(); }
    boolean visual() { return anchor >= 0; }
    boolean visualLines() { return visual() && visualLines; }
    int selectionStart() {
        int p = Math.min(anchor, buffer.cursor());
        return visualLines ? start(p) : p;
    }
    int selectionEnd() {
        int p = Math.max(anchor, buffer.cursor());
        return visualLines ? end(p) : next(p);
    }
    String prompt() { return prompt; }
    String pending() { return (count == 0 ? "" : Integer.toString(count)) + operator; }
    String message() { return message; }

    private Snapshot snapshot() { return new Snapshot(buffer.value(), buffer.cursor()); }
    private void remember(Snapshot before) {
        if (before.text.equals(buffer.value())) return;
        if (undo.size() == 64) undo.removeFirst();
        undo.addLast(before);
        redo.clear();
    }

    private void restore(ArrayDeque<Snapshot> from, ArrayDeque<Snapshot> to) {
        if (from.isEmpty()) return;
        to.addLast(snapshot());
        var target = from.removeLast();
        buffer.setValue(target.text);
        move(target.cursor);
    }

    void redo() {
        if (inserting() || prompting() || visual()) return;
        reset();
        restore(redo, undo);
    }

    private void reset() {
        count = 0;
        column = -1;
        typed.clear();
        operator = prompt = message = "";
    }

    void escape() {
        anchor = -1;
        reset();
        int pos = buffer.cursor();
        if (inserting()) {
            remember(beforeInsert);
            beforeInsert = null;
            if (pos > start(pos)) pos = previous(pos);
        }
        move(pos);
    }

    void backspace() {
        typed.clear();
        if (prompting()) prompt = prompt.substring(0, prompt.offsetByCodePoints(prompt.length(), -1));
        else type('h');
    }

    Action enter(boolean dirty) {
        if (!prompting()) return Action.NONE;
        String arg = prompt.substring(1);
        char kind = prompt.charAt(0);
        reset();
        if (kind != ':') {
            if (!arg.isEmpty()) lastSearch = arg;
            reverseSearch = kind == '?';
            find(reverseSearch);
            return Action.NONE;
        }
        return switch (arg.strip()) {
            case "" -> Action.NONE;
            case "w", "write" -> Action.WRITE;
            case "wq" -> Action.WRITE_QUIT;
            case "x" -> dirty ? Action.WRITE_QUIT : Action.QUIT;
            case "q!", "quit!" -> Action.QUIT;
            case "q", "quit" -> {
                if (dirty) message = "vim.unsaved";
                yield dirty ? Action.NONE : Action.QUIT;
            }
            default -> {
                if (arg.matches("[0-9]{1,6}")) goToLine(Integer.parseInt(arg));
                else message = "vim.unknown";
                yield Action.NONE;
            }
        };
    }

    private void find(boolean reverse) {
        String s = buffer.value();
        int p = buffer.cursor();
        int hit = reverse ? s.lastIndexOf(lastSearch, p - 1) : s.indexOf(lastSearch, p + 1);
        if (hit < 0) hit = reverse ? s.lastIndexOf(lastSearch) : s.indexOf(lastSearch);
        if (lastSearch.isEmpty() || hit < 0) message = "no_match";
        else move(hit);
    }

    private int start(int p) { return buffer.value().lastIndexOf('\n', p - 1) + 1; }
    private int end(int p) {
        int e = buffer.value().indexOf('\n', p);
        return e < 0 ? buffer.value().length() : e;
    }
    private int previous(int p) { return p <= 0 ? 0 : buffer.value().offsetByCodePoints(p, -1); }
    private int next(int p) { return p >= buffer.value().length() ? p : buffer.value().offsetByCodePoints(p, 1); }
    private int first(int p) {
        String s = buffer.value();
        int i = start(p), end = end(p);
        while (i < end && Character.isWhitespace(s.charAt(i))) i++;
        return i;
    }

    private void move(int p) {
        String s = buffer.value();
        p = EditorText.boundary(s, p, false);
        if ((p == s.length() || s.charAt(p) == '\n') && p > start(p)) p = previous(p);
        buffer.moveTo(p);
    }

    private void goToLine(int line) {
        int p = 0;
        while (--line > 0) {
            int e = end(p);
            if (e == buffer.value().length()) break;
            p = e + 1;
        }
        move(first(p));
    }

    private void vertical(boolean up, int steps) {
        String s = buffer.value();
        int p = buffer.cursor(), line = start(p);
        if (column < 0) column = s.codePointCount(line, p);
        while (steps-- > 0) {
            if (up) {
                if (line == 0) break;
                line = start(line - 1);
            } else {
                int e = end(line);
                if (e == s.length()) break;
                line = e + 1;
            }
        }
        move(s.offsetByCodePoints(line, Math.min(column, s.codePointCount(line, end(line)))));
    }

    private int wordKind(int p) {
        int c = buffer.value().codePointAt(p);
        if (Character.isWhitespace(c)) return 0;
        return Character.isLetterOrDigit(c) || c == '_' ? 1 : 2;
    }

    private int word(int p, boolean back) {
        if (back) {
            while (p > 0 && wordKind(previous(p)) == 0) p = previous(p);
            if (p == 0) return p;
            int kind = wordKind(previous(p));
            while (p > 0 && wordKind(previous(p)) == kind) p = previous(p);
        } else {
            int len = buffer.value().length();
            if (p == len) return p;
            int kind = wordKind(p);
            while (p < len && wordKind(p) == kind) p = next(p);
            while (p < len && wordKind(p) == 0) p = next(p);
        }
        return p;
    }

    private int wordEnd(int p) {
        int len = buffer.value().length();
        p = next(p);
        while (p < len && wordKind(p) == 0) p = next(p);
        if (p == len) return p;
        int kind = wordKind(p);
        while (next(p) < len && wordKind(next(p)) == kind) p = next(p);
        return p;
    }

    private void edit(int from, int to, String replacement, int caret, boolean insert) {
        String s = buffer.value();
        if (s.length() - (to - from) + replacement.length() > buffer.characterLimit()) {
            message = "vim.limit";
            return;
        }
        var before = snapshot();
        if (from != to || !replacement.isEmpty()) buffer.setValue(s.substring(0, from) + replacement + s.substring(to));
        if (insert) {
            beforeInsert = before;
            buffer.moveTo(caret);
        } else {
            remember(before);
            move(caret);
        }
    }

    private void lines(String command, int amount) {
        String s = buffer.value();
        int a = start(buffer.cursor()), b = end(a);
        while (--amount > 0 && b < s.length()) b = end(b + 1);
        operateLines(command, a, b);
    }

    private void operateLines(String command, int a, int b) {
        String s = buffer.value();
        register = s.substring(a, b);
        linewise = true;
        if (command.equals("yy")) return;
        if (command.equals("cc")) edit(a, b, "", a, true);
        else if (b < s.length()) edit(a, b + 1, "", a, false);
        else edit(Math.max(0, a - 1), b, "", a == 0 ? 0 : start(a - 1), false);
    }

    private void operateSelection(char key) {
        int a = selectionStart(), b = selectionEnd();
        anchor = -1;
        reset();
        if (visualLines) {
            operateLines(key == 'y' ? "yy" : key == 'c' ? "cc" : "dd", a, b);
        } else {
            register = buffer.value().substring(a, b);
            linewise = false;
            if (key != 'y') edit(a, b, "", a, key == 'c');
        }
        if (key == 'y') move(a);
    }

    private void put(boolean after, int amount) {
        if (register.isEmpty() && !linewise) return;
        String s = buffer.value();
        int p = buffer.cursor();
        int unit = register.length() + (linewise ? 1 : 0);
        if ((long) unit * amount > buffer.characterLimit() - s.length()) { message = "vim.limit"; return; }
        if (linewise) {
            int at = after ? end(p) : start(p);
            edit(at, at, (after ? "\n" + register : register + "\n").repeat(amount), after ? at + 1 : at, false);
        } else {
            int at = after && p < end(p) ? next(p) : p;
            String text = register.repeat(amount);
            edit(at, at, text, at + text.offsetByCodePoints(text.length(), -1), false);
        }
    }

    void type(char key) {
        if (inserting()) return;
        if (prompting()) {
            String input = typed.accept(key);
            if (EditorText.fits(prompt.length(), 0, input, 513)) prompt += input;
            return;
        }
        message = "";
        if (operator.isEmpty() && key >= '0' && key <= '9' && (count != 0 || key != '0')) {
            count = Math.min(buffer.characterLimit(), count * 10 + key - '0');
            return;
        }
        if (visual() && "dycx".indexOf(key) >= 0) {
            operateSelection(key);
            return;
        }
        if (operator.isEmpty() && "gdyc".indexOf(key) >= 0) { operator = String.valueOf(key); return; }
        String command = operator + key;
        int amount = Math.max(1, count);
        int targetColumn = column, targetLine = count == 0 ? Integer.MAX_VALUE : count;
        reset();
        String s = buffer.value();
        int p = buffer.cursor(), a = start(p), b = end(p);
        if (visual() && "vVhjkl0^$gGwbenN/?".indexOf(key) < 0) return;
        switch (command) {
            case "v", "V" -> {
                if (!visual()) anchor = p;
                else if (visualLines == (key == 'V')) anchor = -1;
                visualLines = key == 'V';
            }
            case ":", "/", "?" -> prompt = command;
            case "n", "N" -> find(reverseSearch ^ (key == 'N'));
            case "u" -> restore(undo, redo);
            case "h", "l", "x" -> {
                int to = p;
                if (key == 'h') while (amount-- > 0 && to > a) to = previous(to);
                else while (amount-- > 0 && to < b) to = next(to);
                if (key != 'x') move(to);
                else if (to > p) {
                    register = s.substring(p, to);
                    linewise = false;
                    edit(p, to, "", p, false);
                }
            }
            case "j", "k" -> { column = targetColumn; vertical(key == 'k', amount); }
            case "0" -> move(a);
            case "^" -> move(first(p));
            case "$" -> move(b);
            case "gg" -> goToLine(amount);
            case "G" -> goToLine(targetLine);
            case "w", "b", "e" -> {
                while (amount-- > 0) p = key == 'e' ? wordEnd(p) : word(p, key == 'b');
                move(p);
            }
            case "i", "a", "I", "A" -> {
                int at = switch (key) {
                    case 'I' -> first(p);
                    case 'A' -> b;
                    case 'a' -> p < b ? next(p) : p;
                    default -> p;
                };
                edit(at, at, "", at, true);
            }
            case "o" -> edit(b, b, "\n", b + 1, true);
            case "O" -> edit(a, a, "\n", a, true);
            case "dd", "cc", "yy" -> lines(command, amount);
            case "p", "P" -> put(key == 'p', amount);
            case "D", "C", "d$", "c$", "dw", "cw" -> {
                int to = b;
                if (key == 'w') {
                    to = p;
                    while (amount-- > 0 && to < b) to = Math.min(b, word(to, false));
                    if (command.equals("cw") && p < b && wordKind(p) != 0)
                        while (to > p && wordKind(previous(to)) == 0) to = previous(to);
                }
                register = s.substring(p, to);
                linewise = false;
                edit(p, to, "", p, command.startsWith("c") || key == 'C');
            }
        }
    }
}
