package dev.mclectric.screen;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.List;

/**
 * What a device screen shows, as a status strip: a coloured header (name, a lighter subtitle, an
 * optional attention count and a status glyph at the right end), and a dark body with one big
 * reading on top and a few centred lines under it. Pure — {@link ScreenRenderer} draws it.
 *
 * <p>A text display sizes its background to its widest line and centres the rest, so the body is
 * always {@link #BODY_LINES} tall and padded with a full-width blank line, and the header is padded
 * with spaces out to the glyph. Lines are cut to fit so nothing ever wraps.
 */
public final class Screen {
    /** Pixels in one line: the sign board's width at the chosen scale. */
    public static final int LINE_WIDTH = 100;
    /** Usable pixels (a pixel spare each side). */
    static final int WIDTH = LINE_WIDTH - 2;
    /** Body height in lines; the big reading covers the top {@link #BIG_LINES}. */
    public static final int BODY_LINES = 6;
    public static final int BIG_LINES = 2;
    static final String BLANK = " ".repeat(WIDTH / TextWidth.width(' ') - 1);

    /** Header colour (opaque RGB) and glyph for a state. */
    public record Tone(int rgb, String glyph) {
        public static final Tone LIVE = new Tone(0x2E7D32, "⚡");
        public static final Tone IDLE = new Tone(0x4A4F57, "○");
        public static final Tone ALERT = new Tone(0x9A6400, "!");
        public static final Tone FAULT = new Tone(0xA32D2D, "✖");
        public static final Tone OVERLOAD = new Tone(0xA8521C, "▲");
    }

    static final TextColor SUBTITLE = TextColor.color(0xC8D0DA);
    static final TextColor ATTENTION = TextColor.color(0xFFC247);

    private final String title;
    private final String subtitle;
    private Tone tone = Tone.IDLE;
    private int attention;
    private Component big;
    private final List<Component> lines = new ArrayList<>();

    private Screen(String title, String subtitle) {
        this.title = title;
        this.subtitle = subtitle == null ? "" : subtitle;
    }

    public static Screen titled(String title, String subtitle) {
        return new Screen(title, subtitle);
    }

    public Screen tone(Tone t) { this.tone = t; return this; }
    public Tone tone() { return tone; }

    /** Number of things needing attention, shown as amber "⚠N" in the header. */
    public Screen attention(int n) { this.attention = Math.max(0, n); return this; }

    public Screen big(String reading, TextColor color) {
        this.big = Component.text(reading, color).decorate(TextDecoration.BOLD);
        return this;
    }

    public Screen line(String text, TextColor color) {
        lines.add(Component.text(TextWidth.fit(text, WIDTH), color));
        return this;
    }

    /** A multi-coloured line; the caller keeps it within the width. */
    public Screen line(Component c) {
        lines.add(c);
        return this;
    }

    public Component header() {
        String sub = subtitle.isEmpty() ? "" : "  · " + subtitle;
        String warn = attention > 0 ? "⚠" + attention + " " : "";
        int glyph = TextWidth.width(tone.glyph());
        int room = WIDTH - glyph - TextWidth.width(warn) - TextWidth.width(' ');
        int textRoom = room - TextWidth.width(' ');
        String name = TextWidth.fit(title, textRoom - TextWidth.width(sub));
        if (TextWidth.width(name + sub) > textRoom) sub = "";
        Component out = Component.text(name, NamedTextColor.WHITE);
        if (!sub.isEmpty()) out = out.append(Component.text(sub, SUBTITLE));
        int spaces = Math.max(1, (room - TextWidth.width(name + sub)) / TextWidth.width(' '));
        out = out.append(Component.text(" ".repeat(spaces)));
        if (!warn.isEmpty()) out = out.append(Component.text(warn, ATTENTION));
        return out.append(Component.text(tone.glyph(), NamedTextColor.WHITE));
    }

    public Component bigText() { return big; }

    public Component body() {
        List<Component> all = new ArrayList<>();
        if (big != null) for (int i = 0; i < BIG_LINES; i++) all.add(Component.text(BLANK));
        all.addAll(lines);
        if (big == null) all.add(Component.text(BLANK));
        while (all.size() < BODY_LINES) all.add(Component.text(BLANK));
        return Component.join(JoinConfiguration.newlines(), all);
    }

    public int bodyLines() {
        return Math.max(BODY_LINES, lines.size() + (big == null ? 1 : BIG_LINES));
    }

    /** "▮▮▮▯▯ 61%" in a colour, with the percentage in white. */
    public static Component bar(double fraction, int cells, TextColor color) {
        double f = Double.isFinite(fraction) ? Math.max(0, fraction) : 0;
        int filled = (int) Math.round(Math.min(1, f) * cells);
        if (f > 0 && filled == 0) filled = 1;
        return Component.text("▮".repeat(filled), color)
                .append(Component.text("▯".repeat(cells - filled), NamedTextColor.DARK_GRAY))
                .append(Component.text(" " + Math.round(f * 100) + "%", NamedTextColor.WHITE));
    }
}
