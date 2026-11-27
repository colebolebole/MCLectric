package dev.mclectric.screen;

/**
 * Pixel widths of text in Minecraft's default font (advance, including the 1px gap), so a screen
 * line can be padded to the board's width without ever wrapping. Characters outside the table are
 * counted generously (9px) — overestimating only leaves a little spare room.
 */
public final class TextWidth {
    private TextWidth() { }

    public static int width(char c) {
        if (c == ' ') return 4;
        if (c >= '0' && c <= '9') return 6;
        if (c >= 'A' && c <= 'Z') return c == 'I' ? 4 : 6;
        if (c >= 'a' && c <= 'z') {
            return switch (c) {
                case 'f', 'k' -> 5;
                case 'i' -> 2;
                case 'l' -> 3;
                case 't' -> 4;
                default -> 6;
            };
        }
        return switch (c) {
            case '!', '\'', ',', '.', ':', ';', '|', '·' -> 2;
            case '`' -> 3;
            case '"', '(', ')', '*', '[', ']', '{', '}', '°' -> 4;
            case '<', '>' -> 5;
            case '@', '~' -> 7;
            default -> c < 128 ? 6 : 9;
        };
    }

    public static int width(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) w += width(s.charAt(i));
        return w;
    }

    /** Cuts text to fit {@code max} pixels, ending in "…" when cut. */
    public static String fit(String s, int max) {
        if (width(s) <= max) return s;
        int ellipsis = width('…');
        StringBuilder out = new StringBuilder();
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            int cw = width(s.charAt(i));
            if (w + cw + ellipsis > max) break;
            out.append(s.charAt(i));
            w += cw;
        }
        return out.toString().stripTrailing() + "…";
    }
}
