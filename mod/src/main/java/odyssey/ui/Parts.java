package odyssey.ui;

import static odyssey.ui.Color.alpha;
import static odyssey.ui.Color.mix;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.stream.Stream;

public final class Parts {
    public enum Kind { PLAIN, MAIN, DANGER }

    private static final float[] FILLS = {.76f, .86f, .92f, .88f, .90f, 1};
    private final Ui ui;
    private final Theme t;

    public Parts(Ui ui) {
        this.ui = ui;
        t = ui.theme();
    }

    public Node window(Node... kids) { return Kit.window(ui, kids); }

    public Node page(Node head, Node body, Node foot) {
        Node bar = head == null ? null : Node.column(head, Node.stack().height(3)).pad(Kit.SIDE, 0).fill();
        return window(Node.column(Node.column(Kit.top(ui), bar, body.pad(Kit.SIDE, 0).grow(1)).gap(4).grow(1), foot, Node.stack().height(1)).gap(6).pad(Kit.MARGIN, Kit.MARGIN).grow(1));
    }

    private int slab(Paint p, Node node, int w, int face) {
        Kit.block(p, w, 19, face, ui.within(node), ui.pressed(node));
        return ui.pressed(node) ? 1 : 0;
    }

    private void knob(Paint p, Node node, int x, int w, int h, int face) {
        boolean hot = ui.hovered(node) && node.lock == null;
        Kit.block(p, x, 0, w, h, face, hot, hot && (ui.pressed(node) || ui.dragged(node)));
    }

    private int across(Icon icon, String label) { return (icon == null ? 0 : icon.wide) + (icon != null && label != null ? 5 : 0) + (label == null ? 0 : ui.type().width(label, false) - 1); }

    public Node list(int selected, Node... rows) {
        for (int i = 0; i < rows.length; i++) Kit.open(ui, rows[i], i == selected);
        return Node.column(rows);
    }

    public Node entry(Thing thing, String label, boolean on, Runnable act) {
        return Node.stack(Node.stack().size(19, 19).paint(p -> p.thing(thing, 9 - thing.wide / 2, 9 - thing.tall / 2))).size(19, 19).key(label).says(label, "Category", on ? "selected" : "", "").tip(label).beside().act(act);
    }

    private void sunken(Paint p, int y, int w, int h, int edge) {
        p.box(0, y, w, h).fill(mix(t.night, 0xFF000000, .35), t.night).ring(edge);
        if (h > 9 && !t.contrast) p.box(1, y + 1, w - 2, 1).fill(alpha(0xFF000000, .45));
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
        return keys.gap(1).pad(1, 1).under(p -> {
            Kit.plate(p, keys.width(), keys.height());
        });
    }

    private Node button(int least, Icon icon, String label, String name, Kind kind, boolean on, Runnable act) {
        Node node = Node.stack().size(least, 19).key("button " + name).act(act).says(name, "Button", on ? "on" : "", "");
        node.hue(kind == Kind.DANGER ? Hue.RED : icon == null || kind == Kind.MAIN ? Hue.MAIN : icon.hue);
        return node.paint(p -> {
            int w = node.width();
            boolean off = node.lock != null && !node.busy, lit = on || ui.within(node), main = kind == Kind.MAIN;
            int y = node.bare ? ui.pressed(node) ? 2 : 1 : 0;
            if (node.bare) {
                if (lit && !off) Kit.ground(p, 0, 1, w, 17, on);
            } else if (off) p.box(0, 0, w, 19).fill(t.panelled).ring(t.key);
            else y = slab(p, node, w, main ? t.face : kind == Kind.DANGER ? Theme.ALARM : t.key);
            int at = (w - across(icon, label)) / 2;
            if (icon != null) p.mark(icon, at, y + (17 - icon.tall) / 2, off ? t.faint : label != null && !node.bare ? Theme.WHITE : t.icon(node.hue));
            if (label != null) p.text(label, at + (icon == null ? 0 : icon.wide + 5), y + 5, w, off ? t.faint : node.bare && !lit ? t.soft : Theme.WHITE);
            if (node.busy) p.box(w - 20, 16, 16, 2).fill(t.b).fade().loop(-(w - 24) * p.dot);
            if (ui.focused(node)) p.focus(0, 0, w, 17);
        });
    }

    public Node body(int tier, int size, int room, float light) {
        Node node = Node.stack().size(size, size).key("body");
        if (ui.living()) return node.paint(p -> {
            float half = Math.min(node.width(), node.height()) / 2f;
            Runnable draw = () -> p.body(tier, Math.min(1.3f * FILLS[tier], .95f * room / size) * half, 2 * (int) (half * room / size), node.width() / 2, node.height() / 2, Math.ceilDiv(ui.height(), 720), light);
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
                else if (i % 2 == 1) p.box(x < across ? x - 1 : x, y < down ? y - 1 : y, 1, 1).fill(alpha(t.faint, .75));
            }
            double turn = share * 2 * Math.PI - Math.PI / 2;
            int x = across + (int) Math.round(Math.cos(turn) * radius) - 2, y = down + (int) Math.round(Math.sin(turn) * radius) - 2;
            p.box(x + 1, y, 3, 5).fill(Theme.WHITE).light((float) (.2 + .38 * share));
            p.box(x, y + 1, 5, 3).fill(Theme.WHITE).light((float) (.2 + .38 * share));
        });
    }

    private int ink(int key) {
        return switch (key) {
            case 'a' -> t.a;
            case 'b' -> t.b;
            case 'd' -> mix(t.a, t.ink, .5);
            case 'k' -> 0xFF04030F;
            default -> Theme.WHITE;
        };
    }

    public Node thing(Thing thing, int most, double light) {
        Node node = Node.stack().size(12 * most, 12 * most);
        double shown = t.contrast || ui.plain() ? 1 : light;
        return node.paint(p -> {
            int scale = Math.clamp(node.height() / 12, 1, most);
            p.thing(thing, (node.width() - thing.wide * scale) / 2, (node.height() - thing.tall * scale) / 2, shown, scale);
        });
    }

    public void step(Paint p, int x, int y, int size, boolean done) { p.box(x, y, size, size).fill(done ? t.b : t.key).ring(done ? t.b : t.line); }

    public Node loading() {
        Node node = Node.stack().height(52).fill();
        return node.paint(p -> {
            for (int i = 0; i < 3; i++) p.box(0, i * 18, node.width(), 16).fill(mix(t.key, t.panelled, i / 2.0));
        });
    }

    public void slot(Paint p, int x, int y, int size, int tint, boolean hot, boolean chosen) {
        Theme.Slot slot = t.slot(tint);
        if (hot || chosen) p.box(x, y, size, size).fill(alpha(slot.hot(), .16)).ring(alpha(slot.hot(), hot ? 1 : .75));
    }

    public Node toggle(String label, String help, boolean on, Consumer<Boolean> set) {
        Node node = Node.stack().size(28, 15).act(() -> {
            ui.tick();
            set.accept(!on);
        }).says(label, "Switch", on ? "on" : "off", help);
        return node.paint(p -> {
            boolean off = node.lock != null, lit = on && !off, hot = ui.hovered(node) && !off;
            int x = on ? 15 : 0, top = hot && ui.pressed(node) ? 2 : 1;
            sunken(p, 2, 28, 11, t.line);
            if (lit) Kit.full(p, 0, 2, 28, 11);
            knob(p, node, x, 13, 15, lit ? Theme.WHITE : t.contrast ? t.track : t.line);
            if (on) p.mark(Icon.TICK, x + 3, top + 3, lit ? 0xFF000000 : t.faint);
            else p.box(x + 4, top + 5, 5, 1).fill(off ? t.faint : t.soft);
            if (off) p.mark(Icon.LOCK, -14, 3, t.quiet);
            if (ui.focused(node)) p.focus(0, 0, 28, 15);
        });
    }

    public Node slider(String label, String help, int w, double value, String shown, double step, DoubleConsumer set) {
        Node node = Node.stack().size(w, 13).drag(f -> set.accept(Math.clamp((f * w - 5.5) / (w - 11), 0, 1))).step(way -> set.accept(Math.clamp(value + way * step, 0, 1)));
        return node.says(label, "Slider", shown, help).paint(p -> {
            int filled = (int) Math.round((w - 11) * value);
            sunken(p, 3, w, 5, t.line);
            Kit.full(p, 0, 3, filled + 6, 5);
            knob(p, node, filled, 11, 13, Theme.WHITE);
            if (ui.focused(node)) p.focus(filled, 0, 11, 13);
        });
    }

    public Node select(String label, String help, int w, String value, Runnable act, java.util.function.IntConsumer step) {
        Node node = Node.stack().size(w, 19).act(act).step(step).says(label, "Choice", value, help);
        return node.paint(p -> {
            boolean hot = ui.hovered(node);
            int top = slab(p, node, w, t.key);
            p.text(value, 7, top + 5, w - 25, Theme.WHITE);
            p.mark(Icon.DOWN, w - 15, top + 6, hot ? Theme.WHITE : t.soft);
            if (ui.focused(node)) p.focus(0, 0, w, 18);
        });
    }

    public Node menu(int w, List<String> options, String chosen, Consumer<String> pick) {
        Node list = Node.column().pad(3, 3).width(w).key("menu").modal();
        list.paint(p -> {
            p.cover(0, 0, w, list.height());
            Kit.plate(p, w, list.height());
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
        if (here || ui.within(row)) Kit.ground(p, 0, 0, row.width(), row.height(), false);
        if (here) p.box(0, 0, row.width(), row.height()).ring(Theme.WHITE);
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
            sunken(p, 0, w, 17, ui.hovered(node) ? t.a : t.line);
            if (here || !error.isEmpty()) p.box(0, 0, w, 17).ring(error.isEmpty() ? t.a : Theme.DANGER, error.isEmpty() ? t.b : Theme.DANGER);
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

    public Node area(String key, String hint, int wide, int rows, Edit edit) {
        Node node = Node.stack().size(wide, rows * 10 + 11).key(key).says(hint, "Text field", edit.text(), "");
        node.edit = edit;
        return node.paint(p -> {
            boolean here = ui.focused(node);
            String shown = edit.shown();
            int room = wide - 15, caret = edit.caret();
            int[] starts = wrap(p, shown, room);
            edit.rows(starts);
            int at = edit.row(caret), top = Math.max(0, at - rows + 1);
            sunken(p, 0, wide, node.height(), ui.hovered(node) ? t.a : t.line);
            if (here) p.box(0, 0, wide, node.height()).ring(t.a, t.b);
            if (shown.isEmpty()) p.text(hint, 7, 7, room, t.quiet);
            for (int row = top; row < Math.min(starts.length, top + rows); row++) {
                int from = starts[row], to = row + 1 < starts.length ? starts[row + 1] : shown.length(), y = 7 + (row - top) * 10;
                int first = Math.clamp(edit.from(), from, to), last = Math.clamp(edit.to(), from, to);
                if (here && edit.draft() == 0 && last > first) p.box(7 + p.width(shown.substring(from, first)), y - 1, p.width(shown.substring(first, last).replace('\n', ' ')), 10).fill(alpha(t.a, .5));
                String line = shown.substring(from, to).replace("\n", "");
                if (!line.isEmpty()) p.text(line, 7, y, p.width(line), Theme.TEXT);
                if (here && row == at) p.box(7 + p.width(shown.substring(from, caret)) - (shown.isEmpty() ? 2 : 1), y - 1, 1, 10).fill(t.b);
            }
        });
    }

    private static int[] wrap(Paint p, String text, int room) {
        List<Integer> starts = new java.util.ArrayList<>(List.of(0));
        int from = 0, space = -1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                starts.add(from = i + 1);
                space = -1;
                continue;
            }
            if (c == ' ') space = i;
            else if (i > from && !Character.isLowSurrogate(c) && p.width(text.substring(from, text.offsetByCodePoints(i, 1))) > room) {
                starts.add(from = space >= from ? space + 1 : i);
                space = -1;
            }
        }
        return starts.stream().mapToInt(Integer::intValue).toArray();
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
