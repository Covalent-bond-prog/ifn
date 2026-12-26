package com.covalent.ifn.loom.mpm;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.List;

public final class Html {
    private Html() {}

    public static String run(String op, List<String> args) throws IOException {
        for (String arg : args) checkSize(arg);
        String first = args.getFirst();
        String result = switch (op) {
            case "escape" -> escape(first);
            case "heading" -> wrap("h1", escape(first));
            case "paragraph" -> wrap("p", escape(first));
            case "header" -> wrap("th", escape(first));
            case "cell" -> wrap("td", escape(first));
            case "row" -> wrap("tr", fragment("tr", first));
            case "table" -> wrap("table", fragment("table", first));
            case "page" -> "<!doctype html><html><head><meta charset=\"utf-8\"><title>"
                    + escape(first) + "</title></head><body>" + fragment("body", args.get(1))
                    + "</body></html>";
            default -> throw new IOException("E_FUNCTION");
        };
        checkSize(result);
        return result;
    }

    private static void checkSize(String value) throws IOException {
        if (value.length() > 8192 || value.getBytes(StandardCharsets.UTF_8).length > 8192)
            throw new IOException("E_HTML_SIZE");
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String wrap(String tag, String value) {
        return "<" + tag + ">" + value + "</" + tag + ">";
    }

    private static String fragment(String parent, String value) throws IOException {
        var stack = new ArrayDeque<String>();
        stack.push(parent);
        for (int i = 0; i < value.length();) {
            String container = stack.peek();
            if (value.charAt(i) != '<') {
                int next = value.indexOf('<', i);
                if (next < 0) next = value.length();
                if ((container.equals("table") || container.equals("tr")) && !value.substring(i, next).isBlank())
                    throw new IOException("E_HTML_FRAGMENT");
                i = next;
                continue;
            }
            int end = value.indexOf('>', i + 1);
            if (end < 0) throw new IOException("E_HTML_FRAGMENT");
            String tag = value.substring(i + 1, end);
            if (tag.startsWith("/")) {
                if (stack.size() == 1 || !stack.pop().equals(tag.substring(1)))
                    throw new IOException("E_HTML_FRAGMENT");
            } else {
                boolean allowed = switch (container) {
                    case "body" -> tag.equals("h1") || tag.equals("p") || tag.equals("table");
                    case "table" -> tag.equals("tr");
                    case "tr" -> tag.equals("td") || tag.equals("th");
                    default -> false;
                };
                if (!allowed) throw new IOException("E_HTML_FRAGMENT");
                stack.push(tag);
            }
            i = end + 1;
        }
        if (stack.size() != 1) throw new IOException("E_HTML_FRAGMENT");
        return value;
    }
}
