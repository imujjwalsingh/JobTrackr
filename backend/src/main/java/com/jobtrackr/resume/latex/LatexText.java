package com.jobtrackr.resume.latex;

import java.util.Set;

/** Conversions between LaTeX snippets and plain text. */
public final class LatexText {

    /** Commands whose arguments are layout noise and are dropped entirely. */
    private static final Set<String> DROP_WITH_ARGS = Set.of(
            "vspace", "hspace", "label", "includegraphics", "setlength", "addtolength", "color", "phantom",
            "newpage", "pagebreak", "linebreak", "fontsize", "selectfont", "faIcon", "raisebox");

    private LatexText() {
    }

    /** Best-effort LaTeX to plain text: keeps command arguments, drops layout commands, unescapes specials. */
    public static String toPlain(String latex) {
        StringBuilder out = new StringBuilder(latex.length());
        appendPlain(latex, 0, latex.length(), out);
        return out.toString()
                .replace("---", "—")
                .replace("--", "–")
                .replace("``", "\"")
                .replace("''", "\"")
                .replaceAll("\\s+", " ")
                .replaceAll(" ([,.;:])", "$1")
                .strip();
    }

    /** Escapes plain text for safe insertion into a LaTeX document. */
    public static String escape(String plain) {
        StringBuilder out = new StringBuilder(plain.length() + 16);
        for (char c : plain.toCharArray()) {
            switch (c) {
                case '\\' -> out.append("\\textbackslash{}");
                case '&', '%', '$', '#', '_', '{', '}' -> out.append('\\').append(c);
                case '~' -> out.append("\\textasciitilde{}");
                case '^' -> out.append("\\textasciicircum{}");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    private static void appendPlain(String s, int from, int to, StringBuilder out) {
        int i = from;
        while (i < to) {
            char c = s.charAt(i);
            if (c == '\\') {
                i = handleCommand(s, i, to, out);
            } else if (c == '%') {
                while (i < to && s.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '~') {
                out.append(' ');
                i++;
            } else if (c == '{' || c == '}' || c == '$') {
                i++;
            } else {
                out.append(c);
                i++;
            }
        }
    }

    private static int handleCommand(String s, int i, int to, StringBuilder out) {
        if (i + 1 >= to) {
            return i + 1;
        }
        char next = s.charAt(i + 1);
        if ("%&$#_{}".indexOf(next) >= 0) {
            out.append(next);
            return i + 2;
        }
        if (next == '\\') {
            out.append(' ');
            return skipOptional(s, i + 2, to);
        }
        if (!Character.isLetter(next)) {
            return i + 2;
        }
        int end = i + 1;
        while (end < to && Character.isLetter(s.charAt(end))) {
            end++;
        }
        String name = s.substring(i + 1, end);
        int pos = skipOptional(s, end, to);
        switch (name) {
            case "textbar" -> out.append('|');
            case "textendash" -> out.append('–');
            case "textemdash" -> out.append('—');
            case "ldots", "dots" -> out.append("...");
            case "textasciitilde" -> out.append('~');
            case "textbackslash" -> out.append('\\');
            case "newline" -> out.append(' ');
            default -> { }
        }
        if (DROP_WITH_ARGS.contains(name)) {
            return skipArguments(s, pos, to);
        }
        if (name.equals("href") || name.equals("textcolor")) {
            int firstClose = argumentEnd(s, skipSpaces(s, pos, to), to);
            return firstClose < 0 ? pos : firstClose + 1; // drop URL/colour, the next group is kept as text
        }
        out.append(' ');
        return pos;
    }

    private static int skipArguments(String s, int pos, int to) {
        int p = skipSpaces(s, pos, to);
        while (p < to && s.charAt(p) == '{') {
            int close = LatexSource.matchingBrace(s, p);
            if (close < 0) {
                return to;
            }
            p = skipSpaces(s, close + 1, to);
        }
        return p;
    }

    private static int argumentEnd(String s, int pos, int to) {
        return pos < to && s.charAt(pos) == '{' ? LatexSource.matchingBrace(s, pos) : -1;
    }

    private static int skipOptional(String s, int pos, int to) {
        if (pos < to && s.charAt(pos) == '[') {
            int close = s.indexOf(']', pos);
            return close < 0 || close >= to ? pos : close + 1;
        }
        return pos;
    }

    private static int skipSpaces(String s, int pos, int to) {
        while (pos < to && Character.isWhitespace(s.charAt(pos))) {
            pos++;
        }
        return pos;
    }
}
