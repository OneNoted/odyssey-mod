package odyssey.ui;

import static odyssey.ui.Color.alpha;
import static odyssey.ui.Color.mix;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public final class Kit {
    static final double COVER = .80, HAZE = .24;
    public static final int MARGIN = 3, SIDE = 14, STRIP = 34, HEAD = MARGIN + STRIP;
    private static final int LEAST = 432, LOWEST = 240, VIOLET = 0xFF7A4DE8, CLOUD = 0xFF9E5CDB;

    private Kit() {}

    public static Node edels(Ui ui, long amount, String sign, int color, double light) {
        String text = sign + String.format(Locale.ROOT, "%,d", amount);
        int wide = ui.type().width(text, false);
        return Node.stack().size(wide + 10, 9).paint(p -> {
            p.text(text, 0, 1, wide, color);
            p.art(Art.EDEL, wide + 1, 0, key -> alpha(Art.edel(key), light));
        });
    }

    static int bright(Theme t) {
        int ground = mix(t.glow, t.dusk, COVER), out = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) out = out << 8 | Math.min(255, (int) Math.ceil((ground >> shift & 255) + HAZE * Math.max(t.a >> shift & 255, CLOUD >> shift & 255)));
        return out;
    }

    public static void ground(Paint p, int x, int y, int w, int h, boolean on) {
        Theme t = p.theme;
        lit(p, x, y, w, h, on);
        if (on && !t.contrast) rim(p, x, y, w, h, mix(t.line, t.corner, .45), t.b);
    }

    static void lit(Paint p, int x, int y, int w, int h, boolean on) {
        Theme t = p.theme;
        int fill = on ? t.picked : t.touched;
        cut(p, x, y, w, h, mix(fill, Theme.WHITE, .05), fill);
        if (t.contrast) rim(p, x, y, w, h, Theme.TEXT, Theme.TEXT);
    }

    public static Node open(Ui ui, Node row, boolean on) { return open(ui, row, on, true); }

    public static Node open(Ui ui, Node row, boolean on, boolean framed) {
        Consumer<Paint> above = row.paint;
        return row.paint(p -> {
            if (framed && (on || ui.within(row))) ground(p, 0, 0, row.width(), row.height(), on);
            else if (on || ui.within(row)) lit(p, 0, 0, row.width(), row.height(), on);
            if (above != null) above.accept(p);
        });
    }

    public static Node arrow(boolean open) {
        return Node.stack().size(7, 4).paint(p -> {
            for (int i = 0; i < 4; i++) {
                int y = open ? 3 - i : i;
                p.box(i, y, 1, 1).fill(p.theme.quiet);
                if (i < 3) p.box(6 - i, y, 1, 1).fill(p.theme.quiet);
            }
        });
    }

    public static void plate(Paint p, int w, int h) { plate(p, 0, 0, w, h); }

    public static void plate(Paint p, int x, int y, int w, int h) { plate(p, x, y, w, h, false); }

    public static void plate(Paint p, int x, int y, int w, int h, boolean mine) {
        Theme t = p.theme;
        p.box(x, y + 1, w, h + 1).fill(alpha(0xFF000000, .38));
        p.box(x - 1, y + 1, w + 2, h - 1).fill(alpha(0xFF000000, .30));
        cut(p, x, y, w, h, mix(t.panelled, t.key, .38), t.panelled);
        rim(p, x, y, w, h, mine ? mix(t.line, t.b, .4) : t.line, mine ? t.b : t.corner);
        p.box(x + 2, y + 1, w - 4, 1).fill(alpha(Theme.WHITE, .10));
        p.box(x + 2, y + h - 2, w - 4, 1).fill(alpha(0xFF000000, .28));
    }

    private static void cut(Paint p, int x, int y, int w, int h, int top, int low) {
        p.box(x + 1, y, w - 2, h).fill(top, low);
        p.box(x, y + 1, 1, h - 2).fill(top, low);
        p.box(x + w - 1, y + 1, 1, h - 2).fill(top, low);
    }

    private static void rim(Paint p, int x, int y, int w, int h, int edge, int lit) {
        p.box(x + 1, y, w - 2, 1).fill(edge);
        p.box(x + 1, y + h - 1, w - 2, 1).fill(mix(edge, p.theme.night, .3));
        p.box(x, y + 1, 1, h - 2).fill(edge, mix(edge, p.theme.night, .3));
        p.box(x + w - 1, y + 1, 1, h - 2).fill(edge, mix(edge, p.theme.night, .3));
        for (int across : new int[] {x + 1, x + w - 4}) for (int down : new int[] {y, y + h - 1}) p.box(across, down, 3, 1).fill(down == y ? lit : mix(lit, edge, .55));
        for (int across : new int[] {x, x + w - 1}) for (int down : new int[] {y + 1, y + h - 4}) p.box(across, down, 1, 3).fill(down == y + 1 ? lit : mix(lit, edge, .55));
    }

    public static Node card(Ui ui, Node row, boolean on) {
        Consumer<Paint> above = row.paint;
        return row.paint(p -> {
            plate(p, row.width(), row.height());
            if (on) ground(p, 0, 0, row.width(), row.height(), true);
            else if (ui.within(row)) ground(p, 1, 1, row.width() - 2, row.height() - 2, false);
            if (above != null) above.accept(p);
        });
    }

    public static void strip(Paint p, int w, int h) {
        Theme t = p.theme;
        p.box(0, 0, w, h).fill(mix(t.panelled, t.key, .38), t.panelled);
        if (t.contrast) p.box(0, 0, w, 1).fill(Theme.TEXT);
    }

    public static Node framed(Node node) { return framed(node, false); }

    public static Node framed(Node node, boolean mine) {
        Consumer<Paint> above = node.paint;
        return node.paint(p -> {
            plate(p, 0, 0, node.width(), node.height(), mine);
            if (above != null) above.accept(p);
        });
    }

    public static void nook(Paint p, int x, int y, int size, int hue) { nook(p, x, y, size, size, hue); }

    public static void nook(Paint p, int x, int y, int w, int h, int hue) {
        Theme t = p.theme;
        if (t.contrast) return;
        int color = hue == 0 ? t.corner : hue;
        cut(p, x, y, w, h, mix(t.panelled, t.night, .9), mix(t.panelled, t.night, .5));
        p.box(x + 1, y + h / 3, w - 2, h - h / 3).fill(alpha(color, 0), alpha(color, .20));
    }

    public static void cell(Paint p, int x, int y, int w) {
        Theme t = p.theme;
        double dark = t.contrast ? 1 : .72;
        p.box(x + 1, y + 1, w - 2, 16).fill(alpha(t.night, dark), alpha(t.dusk, dark));
    }

    public static void full(Paint p, int x, int y, int w, int h) {
        Theme t = p.theme;
        if (t.contrast) p.box(x, y, w, h).fill(t.a);
        else p.box(x, y, w, h).across(mix(t.a, VIOLET, .35), t.b);
    }

    public static void veil(Paint p, int x, int y, int w, int h, double dark) { p.box(x, y, w, h).fill(alpha(p.theme.dusk, p.theme.contrast ? 1 : dark)); }

    public static Node turn(boolean open) {
        return Node.stack().size(7, 7).paint(p -> {
            int color = open ? p.theme.b : p.theme.quiet;
            for (int i = 0; i < 4; i++) if (open) p.box(i, 2 + i, 7 - 2 * i, 1).fill(color);
            else p.box(2 + i, i, 1, 7 - 2 * i).fill(color);
        });
    }

    public static Node thin(int wide, double share, boolean done) {
        Node node = (wide > 0 ? Node.stack().size(wide, 3) : Node.stack().height(3).fill()).pace(Motion.GLIDE, true, 0, 0);
        return node.paint(p -> {
            p.part(node.top());
            meter(p, 0, 0, Math.max(1, node.width()), 3, share, done);
        });
    }

    public static void meter(Paint p, int x, int y, int w, int h, double share, boolean done) {
        int full = share <= 0 ? 0 : Math.clamp(Math.round(w * share), 1, w);
        Theme t = p.theme;
        p.box(x, y, w, h).fill(t.track);
        if (full == 0) return;
        if (done) p.box(x, y, full, h).fill(t.full(true));
        else full(p, x, y, full, h);
        if (t.contrast) return;
        p.box(x, y, full, 1).fill(alpha(Theme.WHITE, .22));
        if (full < w) p.box(x + full - 1, y, 1, h).fill(Theme.WHITE);
    }

    static void block(Paint p, int w, int h, int face, boolean hot, boolean down) { block(p, 0, 0, w, h, face, hot, down); }

    public static void block(Paint p, int x, int y, int w, int h, int face, boolean hot, boolean down) {
        Theme t = p.theme;
        boolean bright = face != t.key;
        int lit = hot && !bright ? mix(face, Theme.WHITE, .14) : face;
        cut(p, x, y, w, h, hot && bright ? t.b : t.night, hot && bright ? t.b : t.night);
        if (t.contrast) rim(p, x, y, w, h, Theme.TEXT, Theme.TEXT);
        p.box(x + 1, y + 1, w - 2, h - 2).fill(down ? mix(lit, t.night, .25) : mix(lit, Theme.WHITE, .22));
        p.box(x + 1, y + (down ? 1 : 2), w - 2, down ? h - 2 : h - 3).fill(down ? mix(lit, t.night, .2) : lit, mix(lit, t.night, down ? .1 : .18));
        if (!down) p.box(x + 1, y + h - 3, w - 2, 2).fill(mix(lit, t.night, .5));
    }

    static Node tab(Ui ui, String label, boolean on) {
        Theme t = ui.theme();
        int side = ui.wide() >= 560 ? 10 : 7, text = ui.type().width(label, false), w = text + 2 * side - 1;
        Node node = Node.stack().size(w, 19).key("tab " + label).act(() -> ui.show(label)).says(label, "Tab", on ? "selected" : "", "");
        return node.paint(p -> {
            boolean hot = ui.hovered(node);
            if (on) block(p, w, 19, t.face, false, false);
            else if (hot) ground(p, 0, 0, w, 19, false);
            if (ui.focused(node)) p.focus(3, 3, w - 6, 13);
            p.text(label, side, 5, w, on || hot ? Theme.WHITE : t.soft);
        });
    }

    public static Node top(Ui ui) {
        Node tabs = Node.row().gap(ui.wide() >= 560 ? 3 : 1);
        for (String name : names(ui)) tabs.with(tab(ui, name, name.equals(ui.view().title())));
        Integer coins = ui.coins();
        return Node.row(tabs, Node.space(), coins == null ? null : Node.column(edels(ui, coins, "", Theme.WHITE, 1), Node.stack().height(2))).center().pad(SIDE, 0).height(STRIP).fill().key("top");
    }

    private static List<String> names(Ui ui) { return ui.tabs().isEmpty() ? List.of(ui.view().title()) : ui.tabs().keySet().stream().filter(name -> !name.equals("Shop")).toList(); }

    static Node window(Ui ui, Node... kids) {
        int w = Math.max(LEAST, ui.wide()), h = Math.max(LOWEST, ui.high()), wide = w - 2 * MARGIN, tall = h - 2 * MARGIN;
        return Node.stack(kids).size(w, h).key("window").paint(p -> p.same("window", () -> {
            Theme t = p.theme;
            double solid = t.contrast ? 1 : COVER;
            p.clouded = !t.contrast && !p.plain();
            p.back(MARGIN, MARGIN, wide, tall, 0).fill(alpha(t.dusk, solid), alpha(t.night, solid)).ring(t.glow, t.contrast ? 0 : alpha(t.a, HAZE));
            p.box(MARGIN - 1, MARGIN - 1, wide + 2, tall + 2).ring(alpha(t.night, .85));
            rim(p, MARGIN, MARGIN, wide, tall, t.line, t.corner);
        }));
    }
}
