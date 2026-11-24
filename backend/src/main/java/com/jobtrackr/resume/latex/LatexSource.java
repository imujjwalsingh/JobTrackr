package com.jobtrackr.resume.latex;

/** Low-level helpers over LaTeX source text. */
final class LatexSource {

    private LatexSource() {
    }

    /** Index of the '}' matching the '{' at {@code open}, honouring escaped braces; -1 if unbalanced. */
    static int matchingBrace(String s, int open) {
        int depth = 0;
        for (int i = open; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\') {
                i++; // skip escaped character, e.g. \{ or \}
            } else if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    /**
     * Copy of the source with comments blanked out (same length, so offsets still line up with the
     * original). Parsing runs on this copy; spans are applied to the original.
     */
    static String maskComments(String s) {
        char[] chars = s.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            if (chars[i] == '\\') {
                i++;
            } else if (chars[i] == '%') {
                while (i < chars.length && chars[i] != '\n') {
                    chars[i++] = ' ';
                }
            }
        }
        return new String(chars);
    }
}
