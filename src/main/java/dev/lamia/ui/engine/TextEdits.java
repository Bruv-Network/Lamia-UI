package dev.lamia.ui.engine;

/** Text editing rules shared by text inputs, following vanilla's EditBox. */
public final class TextEdits {

    private TextEdits() {}

    /** Vanilla's chat rule: no control characters, no DEL and no section sign, which starts a format code. */
    public static String allowed(String text) {
        StringBuilder out = new StringBuilder(text.length());
        text.codePoints().filter(c -> c >= ' ' && c != 127 && c != '§').forEach(out::appendCodePoint);
        return out.toString();
    }

    /** Vanilla's word jump: from {@code from}, skip spaces, then non-spaces, in {@code direction}. */
    public static int wordStep(String text, int from, int direction) {
        int i = from;
        if (direction < 0) {
            while (i > 0 && gap(text.charAt(i - 1))) i--;
            while (i > 0 && !gap(text.charAt(i - 1))) i--;
        } else {
            while (i < text.length() && !gap(text.charAt(i))) i++;
            while (i < text.length() && gap(text.charAt(i))) i++;
        }
        return i;
    }

    /** Spaces and, in a multi-line text, line breaks separate words. */
    private static boolean gap(char c) {
        return c == ' ' || c == '\n';
    }

    /** The end of the word at {@code from}. */
    public static int wordEnd(String text, int from) {
        int i = from;
        while (i < text.length() && !gap(text.charAt(i))) i++;
        return i;
    }
}
