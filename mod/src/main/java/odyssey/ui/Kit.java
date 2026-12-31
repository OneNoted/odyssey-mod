package odyssey.ui;

import static odyssey.ui.Color.alpha;
import static odyssey.ui.Color.mix;

import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Consumer;

public final class Kit {
    static final double COVER = .80, GLASS = .60, HAZE = .24;
    public static final int MARGIN = 3, SIDE = 14, STRIP = 34, HEAD = MARGIN + STRIP;
    private static final int LEAST = 432, LOWEST = 240, VIOLET = 0xFF7A4DE8, STAR = 0xFFC3CCF0, STARS = 440;

    private Kit() {}

    public static Node edels(Ui ui, long amount, String sign, int color, double light) {
        String text = sign + String.format(Locale.ROOT, "%,d", amount);
        int wide = ui.type().width(text, false);
        return Node.stack().size(wide + 10, 9).paint(p -> {
            p.text(text, 0, 1, wide, color);
            p.art(Art.EDEL, wide + 1, 0, key -> alpha(Art.edel(key), light));
        });
    }

    public static void ground(Paint p, int x, int y, int w, int h, boolean on) {
        Theme t = p.theme;
        if (t.contrast) p.box(x, y, w, h).fill(on ? t.picked : t.touched).ring(Theme.TEXT);
        else p.box(x, y, w, h).fill(on ? alpha(t.a, .27) : alpha(Theme.WHITE, .09));
    }

    public static Node open(Ui ui, Node row, boolean on) {
        Consumer<Paint> above = row.paint;
        return row.paint(p -> {
            if (on || ui.within(row)) ground(p, 0, 0, row.width(), row.height(), on);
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

    public static void plate(Paint p, int x, int y, int w, int h) {
        Theme t = p.theme;
        p.box(x - 1, y - 1, w + 2, h + 2).ring(alpha(0xFF000000, .5));
        p.box(x, y, w, h).fill(alpha(t.panelled, t.contrast ? 1 : .94)).ring(t.line);
    }

    public static Node pane(Node node) {
        Consumer<Paint> above = node.paint;
        return node.paint(p -> {
            Theme t = p.theme;
            p.box(0, 0, node.width(), node.height()).fill(alpha(t.night, t.contrast ? 1 : .36)).ring(t.contrast ? Theme.TEXT : 0);
            if (above != null) above.accept(p);
        });
    }

    public static void strip(Paint p, int w, int h) { p.box(0, 0, w, h).fill(p.theme.panelled).ring(p.theme.contrast ? Theme.TEXT : 0); }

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
        int lit = hot && !bright ? mix(face, Theme.WHITE, .14) : face, edge = t.contrast ? Theme.TEXT : hot && bright ? t.b : t.night;
        p.box(x + 1, y, w - 2, h).fill(edge);
        p.box(x, y + 1, w, h - 2).fill(edge);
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
            p.clouded = !t.contrast && !p.plain() && ui.view().title().equals("Level");
            double solid = t.contrast ? 1 : p.clouded ? COVER : GLASS;
            p.back(MARGIN, MARGIN, wide, tall, 0).fill(alpha(t.dusk, solid), alpha(t.night, solid)).ring(p.clouded ? t.glow : alpha(t.glow, .3), p.clouded ? alpha(t.a, HAZE) : 0);
            p.box(MARGIN - 1, MARGIN - 1, wide + 2, tall + 2).ring(alpha(t.night, .85));
            p.box(MARGIN, MARGIN, wide, tall).ring(t.contrast ? Theme.TEXT : alpha(t.b, .28));
            Random dice = new Random(STARS);
            if (p.clouded) for (int i = 0; i < Math.min(600, wide * tall / STARS); i++) p.box(MARGIN + dice.nextInt(wide), MARGIN + dice.nextInt(tall), 1, 1).fill(alpha(STAR, .5 * Math.pow(dice.nextDouble(), 3)));
        }));
    }
}
