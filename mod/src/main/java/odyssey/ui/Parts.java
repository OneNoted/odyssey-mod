package odyssey.ui;

import static odyssey.ui.Color.alpha;
import static odyssey.ui.Color.mix;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.stream.Stream;
import odyssey.Brand;

public final class Parts {
    public enum Kind { PLAIN, MAIN, DANGER }

    static final int SHADE = 0x61000000, INVENTORY = 0xC8101010;
    private static final float[] FILLS = {1.05f, 1.10f, .92f, 1.12f, 1.12f, 1.12f}, REACH = {1.2f, 1.4f, 1.2f, 1.3f, 1.4f, 1.35f};
    private final Ui ui;
    private final Theme t;

    public Parts(Ui ui) {
        this.ui = ui;
        t = ui.theme();
    }

    public Node window(int w, int h, Node... kids) {
        return Node.stack(kids).size(w, h).key("window").paint(p -> p.same("window", () -> {
            p.back(-2000, -2000, 5000, 5000, ui.shaded() ? INVENTORY : alpha(t.ink, .24));
            sheet(p, w, h, 24, .88);
        }));
    }

    public Node page(Node end, Node body, Node foot) {
        Node tabs = tabs();
        int gaps = tabs.kids.size() - 1, free = ui.pageWide() - 25 - span(tabs) - (end == null ? 0 : end.least(ui.type()) + 4);
        boolean below = free + 6 * gaps < 0, fills = end != null && end.fills();
        if (free < 0 && !below) tabs.gap(6 + Math.floorDiv(free, gaps));
        Node head = Node.row(tabs, fills && !below ? null : Node.space(), below ? null : end, Node.stack().width(1)).gap(4).center().pad(10, 0).height(20).fill();
        Node second = below ? Node.row(fills ? null : Node.space(), end).pad(16, 0).fill() : null;
        return window(ui.pageWide(), ui.pageHigh(), Node.column(head, second, body.pad(12, 0).grow(1), foot).pad(0, 6).gap(8).grow(1));
    }

    public Node split(Node side, Node list) { return split(side, null, list); }
    public Node split(Node side, Node head, Node list) { return split(side(), side, head, list); }
    public Node split(int wide, Node side, Node list) { return split(wide, side, null, list); }

    private Node split(int wide, Node side, Node head, Node list) {
        return Node.row(side.fades().pad(4, 0).width(wide + 8).tall(ui.roomy() ? 290 : 198), Node.column(head, list.scroll().rail(-7).grow(1)).gap(8).grow(1)).gap(12);
    }

    public Node help() { return Node.row(Node.stack().width(side()), Node.text(ui.hint(), t.quiet)).gap(24).pad(16, 0).key("help"); }
    private int side() { return ui.roomy() ? 172 : 139; }

    private void sheet(Paint p, int w, int h, int shadow, double strength) {
        if (ui.calmly()) {
            slate(p, w, h);
            return;
        }
        double solid = t.contrast ? 1 : strength;
        p.glow(0, 0, w, h, shadow, alpha(0xFF000000, .5)).cut(4);
        p.box(0, 0, w, h).cut(4).fill(alpha(mix(t.panel, t.raised, .5), solid), alpha(t.deep, solid)).ring(t.contrast ? Theme.TEXT : mix(t.panel, t.trim, .8));
    }

    public void slate(Paint p, int w, int h) {
        p.box(0, 0, w, h).cut(4).fill(alpha(mix(t.ink, t.lit, .5), t.contrast ? 1 : .94), alpha(t.ink, t.contrast ? 1 : .94)).ring(t.contrast ? Theme.TEXT : alpha(t.trimLit, .55));
    }

    public Node tabs() {
        List<String> names = ui.tabs().isEmpty() ? List.of(ui.view().title()) : List.copyOf(ui.tabs().keySet());
        Node row = Node.row().gap(6);
        for (String name : names) row.with(tab(name, name.equals(ui.view().title()), () -> ui.show(name)));
        return row.under(p -> {
            for (Node tab : row.kids) if (tab.value.equals("selected")) p.line(tab.at[0] - row.at[0] + 6, 16, tab.width() - 12, 1);
        });
    }

    public static int span(Node tabs) { return tabs.kids.stream().mapToInt(tab -> tab.wide() + 6).sum() - 6; }

    public Node tab(String label, boolean on, Runnable act) {
        int w = ui.type().width(label, false);
        Node node = Node.stack().size(w + 12, 20).key("tab " + label).act(act).says(label, "Tab", on ? "selected" : "", "");
        return node.paint(p -> {
            boolean hot = ui.hovered(node);
            if (hot && !on) p.box(6, 16, w, 1).fill(t.b);
            if (ui.focused(node)) p.focus(3, 1, w + 6, 17);
            p.same("tab " + label, () -> p.text(label, 6, ui.pressed(node) ? 6 : 5, w, on || hot ? Theme.WHITE : t.quiet));
        });
    }

    private int slab(Paint p, Node node, int w, int edge, int end) {
        boolean hot = ui.within(node), grey = edge == t.trimLit;
        int sink = ui.pressed(node) ? 2 : 0;
        int with = grey ? Theme.WHITE : 0xFF000000;
        double much = grey ? hot ? .55 : 0 : hot ? 0 : .12;
        int left = t.contrast ? Theme.TEXT : mix(edge, with, much), right = t.contrast ? Theme.TEXT : mix(end, with, much);
        p.box(0, 2, w, 17).cut(3).across(mix(left, t.ink, .72), mix(right, t.ink, .72)).ring(mix(left, t.ink, .5), mix(right, t.ink, .5));
        p.box(0, sink, w, 17).cut(3).fill(hot ? t.lit : mix(t.ink, t.lit, .62), hot ? t.raised : mix(t.ink, t.lit, .22)).ring(left, right);
        if (sink == 0) p.box(3, 1, w - 6, 1).fill(alpha(Theme.WHITE, hot ? .28 : .14));
        return sink;
    }

    public void ground(Paint p, int x, int y, int w, int h, boolean on) {
        p.box(x, y, w, h).cut(2).fill(alpha(Theme.WHITE, t.contrast ? on ? .3 : .15 : on ? .075 : .04)).ring(t.contrast ? Theme.TEXT : 0);
        if (on) p.line(x + 2, y + h - 1, w - 4, 1);
    }

    private void knob(Paint p, Node node, int x, int w, int face, boolean bright) {
        boolean hot = ui.hovered(node) && node.lock == null, down = hot && (ui.pressed(node) || ui.dragged(node));
        int top = down ? 2 : 1;
        p.box(x - 1, top - 1, w + 2, face + 3 + 1 - top).cut(3).fill(0xFF000000);
        p.box(x, top, w, face + 2 - top).cut(2).fill(bright ? 0xFF8E8E8E : hot ? t.trimLit : t.trim);
        if (bright) p.box(x, top, w, face).cut(2).fill(Theme.WHITE, 0xFFE6E6E6);
        else p.box(x + 1, top + 1, w - 2, face - 2).cut(1).fill(hot ? t.lit : t.raised, hot ? t.raised : t.deep);
    }

    private int across(Icon icon, String label) { return (icon == null ? 0 : icon.wide) + (icon != null && label != null ? 5 : 0) + (label == null ? 0 : ui.type().width(label, false) - 1); }

    private void fill(Paint p, int x, int y, int w, int h, Icon icon, String label, int color) {
        int at = x + (w - across(icon, label)) / 2;
        if (icon != null) p.mark(icon, at, y + (h - icon.tall) / 2, color);
        if (label != null) p.text(label, at + (icon == null ? 0 : icon.wide + 5), y + (h - 7) / 2, w, color);
    }

    public Node list(int selected, Node... rows) { return grounds(selected, Node.column(rows)); }
    public Node tiles(int least, int selected, Node... rows) { return grounds(selected, Node.tiles(least, rows)); }

    private Node grounds(int selected, Node list) {
        return list.under(p -> {
            for (int i = 0; i < list.kids.size(); i++) {
                Node row = list.kids.get(i);
                if (i == selected || ui.within(row)) ground(p, row.at[0] - list.at[0], row.at[1] - list.at[1], row.width(), row.height() - 1, i == selected);
            }
        });
    }

    public Node entry(Thing thing, String label, boolean on, Runnable act) {
        return entry(label, on, act).width(19).tip(label).beside().with(Node.stack().size(19, 19).paint(p -> p.thing(thing, 9 - thing.wide / 2, 9 - thing.tall / 2)));
    }

    public Node entry(String label, boolean on, boolean any, Runnable act) {
        return entry(label, on, act).pad(6, 0).with(Node.text(label, on ? Theme.WHITE : any ? t.soft : t.trimLit)).center().fill();
    }

    private Node entry(String label, boolean on, Runnable act) {
        Node row = Node.row().height(20).key(label).says(label, "Category", on ? "selected" : "", "").act(act);
        return row.paint(p -> {
            if (ui.focused(row)) p.focus(3, 3, row.width() - 6, row.height() - 7);
        });
    }

    private void sunken(Paint p, int x, int y, int w, int h, int cut, int edge) {
        p.box(x, y, w, h).cut(cut).fill(0xFF000000, t.contrast ? t.ink : t.deep).ring(t.contrast ? Theme.TEXT : edge);
    }

    public Node button(String label, Icon icon, Kind kind, Runnable act) { return button(across(icon, label) + 16, icon, label, label, kind, false, act); }
    public Node key(Icon icon, String label, boolean on, Runnable act) { return button(17, icon, null, label, Kind.PLAIN, on, act).tip(label); }

    public Node bar(Node... keys) { return bar(Node.row(keys)); }

    public Node tower(Node... keys) {
        for (Node key : keys) if (key != null) key.beside();
        return bar(Node.column(keys));
    }

    private Node bar(Node keys) {
        for (Node key : keys.kids) key.bare = true;
        return keys.gap(1).pad(1, 1).under(p -> sunken(p, 0, 0, keys.width(), keys.height(), 2, t.trim));
    }

    private Node button(int least, Icon icon, String label, String name, Kind kind, boolean on, Runnable act) {
        Node node = Node.stack().size(least, 19).key("button " + name).act(act).says(name, "Button", on ? "on" : "", "");
        node.hue(kind == Kind.DANGER ? Hue.RED : icon == null || kind == Kind.MAIN ? Hue.MAIN : icon.hue);
        return node.paint(p -> {
            int w = node.width();
            boolean off = node.lock != null && !node.busy, lit = on || ui.within(node), main = kind == Kind.MAIN;
            int y = node.bare ? ui.pressed(node) ? 2 : 1 : 0;
            if (node.bare) {
                if (lit && !off) ground(p, 0, 1, w, 17, on);
            } else if (off) p.box(0, 0, w, 17).cut(3).fill(alpha(t.ink, .4)).ring(t.trim);
            else {
                int edge = main ? t.a : kind == Kind.DANGER ? Theme.BAD : t.trimLit;
                y = slab(p, node, w, edge, main ? t.b : edge);
            }
            int at = (w - across(icon, label)) / 2;
            if (icon != null) p.mark(icon, at, y + (17 - icon.tall) / 2, off ? t.trimLit : label != null && !node.bare ? Theme.WHITE : t.icon(node.hue));
            if (label != null) p.text(label, at + (icon == null ? 0 : icon.wide + 5), y + 5, w, off ? t.trimLit : node.bare && !lit ? t.soft : Theme.WHITE);
            if (node.busy) p.box(w - 20, 13, 16, 1).fill(t.b).fade().loop(-(w - 24) * p.dot);
            if (ui.focused(node)) p.focus(0, 0, w, 17);
        });
    }

    public Node body(int tier, int size, int room, float light) {
        Node node = Node.stack().size(size, size).key("body");
        if (ui.living()) return node.paint(p -> {
            float half = Math.min(node.width(), node.height()) / 2f, reach = half * room / size;
            Runnable draw = () -> p.body(tier, Math.min(half * FILLS[tier], reach / REACH[tier]), 2 * (int) reach, node.width() / 2, node.height() / 2, Math.ceilDiv(ui.height(), 720), light);
            if (p.bodies.isEmpty()) p.same("body", draw);
            else draw.run();
        });
        return node.paint(p -> {
            int scale = Math.min(node.width(), node.height()) / 11, left = (node.width() - 9 * scale) / 2, top = (node.height() - 9 * scale) / 2;
            for (int y = 0; y < 9; y++) for (int from = 0, to; from < 9; from = to) {
                int key = Art.MARKS[tier].key(from, y);
                for (to = from + 1; to < 9 && Art.MARKS[tier].key(to, y) == key; ) to++;
                if (key != 0) p.box(left + from * scale, top + y * scale, (to - from) * scale, scale).fill(alpha(ink(key), light));
            }
        });
    }

    public Node orbit(int size, double share) {
        Node node = Node.stack().size(size, size);
        return node.paint(p -> {
            int across = node.width() / 2, down = node.height() / 2, radius = Math.min(across, down) - 3, dots = (int) Math.round(2 * Math.PI * radius / 3);
            for (int i = 0; i < dots; i++) {
                double at = i / (double) dots, turn = at * 2 * Math.PI - Math.PI / 2;
                int x = across + (int) Math.round(Math.cos(turn) * radius), y = down + (int) Math.round(Math.sin(turn) * radius);
                if (at < share) p.box(x - 1, y - 1, 2, 2).fill(mix(t.a, t.b, at / share)).light((float) (.2 + .38 * at));
                else if (i % 2 == 1) p.box(x < across ? x - 1 : x, y < down ? y - 1 : y, 1, 1).fill(alpha(t.trimLit, .75));
            }
            double turn = share * 2 * Math.PI - Math.PI / 2;
            int x = across + (int) Math.round(Math.cos(turn) * radius) - 2, y = down + (int) Math.round(Math.sin(turn) * radius) - 2;
            p.box(x, y, 5, 5).cut(1).fill(Theme.WHITE).light((float) (.2 + .38 * share));
        });
    }

    public void mark(Paint p, int tier, int x, int y) { p.art(Art.MARKS[tier], x, y, this::ink); }

    private int ink(int key) {
        return switch (key) {
            case 'a' -> t.a;
            case 'b' -> t.b;
            case 'd' -> mix(t.a, t.ink, .5);
            case 'k' -> 0xFF04030F;
            default -> Theme.WHITE;
        };
    }

    public Node mark(int tier) { return Node.stack().size(9, 9).paint(p -> mark(p, tier, 0, 0)); }

    public Node purse(Number coins) { return coins == null ? null : shards((int) Math.min(Integer.MAX_VALUE, coins.longValue()), false); }

    public Node shards(int amount, boolean quiet) {
        String number = String.format(Locale.ROOT, "%,d", amount);
        return Node.stack().size(7 + ui.type().width(number, false), 9).paint(p -> {
            p.art(Art.SHARD, -2, 0, key -> alpha(mix(Art.shard(key), Theme.WHITE, t.contrast ? .4 : 0), quiet ? .85 : 1));
            p.text(number, 8, 1, ui.type().width(number, false), quiet ? t.quiet : Theme.TEXT);
        });
    }

    public Node thing(Thing thing, int most, double light) {
        Node node = Node.stack().size(12 * most, 12 * most);
        double shown = t.contrast || ui.plain() ? 1 : light;
        return node.paint(p -> {
            int scale = Math.clamp(node.height() / 12, 1, most);
            p.thing(thing, (node.width() - thing.wide * scale) / 2, (node.height() - thing.tall * scale) / 2, shown, scale);
        });
    }

    public Node meter(int high, double share, boolean done) {
        Node node = Node.stack().height(high).fill().pace(Motion.GLIDE, true, 0, 0);
        return node.paint(p -> {
            p.part(node.top());
            meter(p, 0, 0, node.width(), high, share, done);
        });
    }

    public static void meter(Paint p, int x, int y, int w, int h, double share, boolean done) {
        Theme t = p.theme;
        int filled = share <= 0 ? 0 : Math.clamp(Math.round(w * share), 1, w);
        p.box(x, y, w, h).fill(t.lit);
        if (filled > 0) p.box(x, y, filled, h).across(t.low(done), t.high(done));
        if (filled > 0 && filled < w) p.box(x + filled - 1, y, 1, h).fill(Theme.WHITE);
    }

    public void step(Paint p, int x, int y, int size, boolean done) { p.box(x, y, size, size).cut(size / 3).fill(done ? t.b : 0).ring(done ? t.b : alpha(t.trimLit, .8)); }

    public Node notice(Icon icon, int tint, String text, String link, int w, Runnable act) {
        Node node = Node.stack().size(w, 32).key("notice " + text).says(text, "Notice", link, "").act(act);
        return node.paint(p -> {
            int end = link.isEmpty() ? w - 11 : w - 11 - p.width(link);
            notice(p, icon, tint, text, w, end - (link.isEmpty() ? 28 : 36));
            if (link.isEmpty()) return;
            p.text(link, end, 13, w, ui.hovered(node) ? Theme.WHITE : t.b);
            p.box(end, 22, w - 11 - end, 1).fill(t.a);
        });
    }

    public void notice(Paint p, Icon icon, int tint, String text, int w, int room) {
        if (!ui.calmly()) p.back(0, 0, w, 32, alpha(t.ink, .24)).cut(4);
        sheet(p, w, 32, 10, .94);
        p.icon(icon, 11, 12, tint == 0 ? t.b : tint);
        p.text(text, 28, 13, room, Theme.TEXT);
    }

    public Node loading() {
        Node node = Node.stack().height(52).fill();
        return node.paint(p -> {
            for (int i = 0; i < 3; i++) p.box(0, i * 18, node.width(), 16).cut(2).fill(alpha(t.lit, .45 - i * .14));
        });
    }

    public void slot(Paint p, int x, int y, int tint, boolean hot, boolean chosen) {
        Theme.Slot slot = t.slot(tint);
        p.box(x, y, 18, 18).cut(1).fill(hot ? slot.low() : slot.top(), hot ? slot.lit() : slot.low()).ring(hot ? slot.hot() : slot.rim());
        if (chosen) p.box(x - 1, y - 1, 20, 20).cut(2).ring(Theme.WHITE);
    }

    public Node toggle(String label, String help, boolean on, Consumer<Boolean> set) {
        Node node = Node.stack().size(28, 15).act(() -> {
            ui.tick();
            set.accept(!on);
        }).says(label, "Switch", on ? "on" : "off", help);
        return node.paint(p -> {
            boolean off = node.lock != null, lit = on && !off, hot = ui.hovered(node) && !off;
            int x = on ? 15 : 0, top = hot && ui.pressed(node) ? 2 : 1;
            sunken(p, 0, 2, 28, 11, 2, t.trim);
            if (lit) p.box(0, 2, 28, 11).cut(2).across(t.a, t.b);
            knob(p, node, x, 13, 11, lit);
            if (on) p.mark(Icon.TICK, x + 3, top + 3, lit ? 0xFF000000 : t.trimLit);
            else p.box(x + 4, top + 5, 5, 1).fill(off ? t.trimLit : t.soft);
            if (off) p.mark(Icon.LOCK, -14, 3, t.quiet);
            if (ui.focused(node)) p.focus(0, 0, 28, 15);
        });
    }

    public Node slider(String label, String help, int w, double value, String shown, double step, DoubleConsumer set) {
        Node node = Node.stack().size(w, 13).drag(f -> set.accept(Math.clamp((f * w - 5.5) / (w - 11), 0, 1))).step(way -> set.accept(Math.clamp(value + way * step, 0, 1)));
        return node.says(label, "Slider", shown, help).paint(p -> {
            int filled = (int) Math.round((w - 11) * value);
            sunken(p, 0, 3, w, 5, 1, t.trim);
            p.box(0, 3, filled + 6, 5).cut(1).across(t.a, mix(t.a, t.b, value));
            knob(p, node, filled, 11, 9, true);
            if (ui.focused(node)) p.focus(filled, 0, 11, 13);
        });
    }

    public Node select(String label, String help, int w, String value, Runnable act, java.util.function.IntConsumer step) {
        Node node = Node.stack().size(w, 19).act(act).step(step).says(label, "Choice", value, help);
        return node.paint(p -> {
            boolean hot = ui.hovered(node);
            int top = slab(p, node, w, t.trimLit, t.trimLit);
            p.text(value, 7, top + 5, w - 25, Theme.WHITE);
            p.mark(Icon.DOWN, w - 15, top + 6, hot ? Theme.WHITE : t.soft);
            if (ui.focused(node)) p.focus(0, 0, w, 18);
        });
    }

    public Node menu(int w, List<String> options, String chosen, Consumer<String> pick) {
        Node list = Node.column().pad(3, 3).width(w).key("menu").modal();
        list.paint(p -> {
            p.cover(0, 0, w, list.height());
            p.back(0, 0, w, list.height(), alpha(t.ink, .24)).cut(4);
            sheet(p, w, list.height(), 10, .94);
        });
        for (String option : options) {
            Node row = Node.stack().size(w - 6, 16).key(option).act(() -> pick.accept(option)).says(option, "Option", option.equals(chosen) ? "selected" : "", "");
            list.with(row.paint(p -> {
                fill(ui, p, row);
                p.text(option, 6, 4, w - 18, option.equals(chosen) ? Theme.WHITE : t.soft);
            }));
        }
        return list;
    }

    public static void fill(Ui ui, Paint p, Node row) {
        boolean here = ui.focused(row);
        Theme t = ui.theme();
        p.box(0, 0, row.width(), row.height()).cut(2).fill(alpha(t.lit, here ? .5 : ui.within(row) ? .8 : 0)).ring(alpha(Theme.WHITE, here ? 1 : 0));
    }

    public Node field(String key, String hint, Icon icon, int least, Edit edit, String error, String... right) {
        Node node = Node.stack().size(least, 17).key(key).says(hint, "Text field", edit.text(), "");
        node.edit = edit;
        return node.paint(p -> {
            int w = node.width();
            boolean here = ui.focused(node);
            String shown = edit.shown();
            int x = icon == null ? 7 : 20, free = w - x - 7;
            String wish = "", end = shown.isEmpty() ? "" : fits(p, free - p.width(shown), right);
            if (shown.isEmpty()) for (String shorter : List.of(hint, hint.split(",")[0], "")) {
                wish = shorter;
                end = fits(p, free - p.width(wish), right);
                if (p.width(wish) <= free && (right.length == 0 || !end.isEmpty())) break;
            }
            int taken = end.isEmpty() ? 0 : p.width(end) + 7, room = Math.max(0, w - x - 7 - taken), from = 0, caret = edit.caret();
            while (from < caret && p.width(shown.substring(from, caret)) > room) from = shown.offsetByCodePoints(from, 1);
            sunken(p, 0, 0, w, 17, 2, ui.hovered(node) ? t.trimLit : t.trim);
            if (here || !error.isEmpty()) p.box(0, 0, w, 17).cut(2).ring(error.isEmpty() ? t.a : Theme.DANGER, error.isEmpty() ? t.b : Theme.DANGER);
            if (!error.isEmpty()) p.text(error, 1, 20, w * 2, Theme.DANGER);
            if (icon != null) p.mark(icon, 8, (17 - icon.tall) / 2, here ? t.b : t.quiet);
            if (taken > 0) p.text(end, w - taken, 5, taken, t.quiet);
            int start = Math.max(from, edit.from()), last = Math.max(start, edit.draft() > 0 ? edit.from() + edit.draft() : edit.to());
            int left = x + p.width(shown.substring(from, start)), wide = Math.min(room, p.width(shown.substring(start, last)));
            if (here && last > start) p.box(left, edit.draft() > 0 ? 14 : 3, wide, edit.draft() > 0 ? 1 : 11).fill(edit.draft() > 0 ? t.b : alpha(t.a, .5));
            if (!shown.isEmpty()) words(p, shown, from, from + end(p, shown.substring(from), room).length(), x, edit.known());
            else p.text(wish, x, 5, room, t.quiet);
            if (here) p.box(x + p.width(shown.substring(from, caret)) - (shown.isEmpty() ? 2 : 0), 4, 1, 10).fill(t.b);
        });
    }

    private void words(Paint p, String text, int from, int end, int x, List<Edit.Span> known) {
        for (Edit.Span span : known) {
            int left = Math.clamp(span.from(), from, end), right = Math.clamp(span.to(), left, end);
            if (left == right) continue;
            x = word(p, text.substring(from, left), x, Theme.TEXT);
            x = word(p, text.substring(left, right), x, t.b);
            from = right;
        }
        word(p, text.substring(from, end), x, Theme.TEXT);
    }

    private static int word(Paint p, String text, int x, int color) {
        if (!text.isEmpty()) p.text(text, x, 5, p.width(text), color);
        return x + p.width(text);
    }

    private static String fits(Paint p, int room, String... texts) { return Stream.of(texts).filter(text -> p.width(text) + 8 <= room).findFirst().orElse(""); }

    private static String end(Paint p, String text, int room) {
        while (!text.isEmpty() && p.width(text) > room) text = text.substring(0, text.offsetByCodePoints(text.length(), -1));
        return text;
    }
}
