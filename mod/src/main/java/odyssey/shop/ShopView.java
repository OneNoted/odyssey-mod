package odyssey.shop;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import odyssey.home.Door;
import odyssey.home.Where;
import odyssey.net.Asks;
import odyssey.net.Model;
import odyssey.net.Wire;
import odyssey.shop.Looks.Look;
import odyssey.ui.Color;
import odyssey.ui.Icon;
import odyssey.ui.Key;
import odyssey.ui.Node;
import odyssey.ui.Paint;
import odyssey.ui.Parts;
import odyssey.ui.Theme;
import odyssey.ui.Ui;

public final class ShopView implements Ui.View {
    private static final int LEFT = 16, SIDE = 132, RIGHT = 164, EDGE = 432, TOP = 36, GAP = 8, WIDE = 130, TALL = 60, PAGE = 6, HEAD = 56;
    private final Faces faces;
    private final Asks asks;
    private final Runnable refresh;
    private final Door door;
    private Door.Now now;
    private final Set<String> bought = new HashSet<>();
    private Model.Snapshot data;
    private Looks looks;
    private int version = -1, page;
    private String pick, trouble = "", slot, item;
    private Look offer;
    private boolean busy, arrows;
    private Model.Me worn;
    private Ui ui;

    public ShopView(Faces faces, Asks asks, Runnable refresh, Door door) {
        this.door = door;
        this.faces = faces;
        this.asks = asks;
        this.refresh = refresh;
    }

    @Override
    public String title() { return "Shop"; }

    @Override
    public boolean stale() { return now != door.now() || looks != Looks.now() || version != faces.version(); }

    @Override
    public boolean escape() {
        boolean was = offer != null;
        offer = null;
        return was;
    }

    private List<Look> shelf() { return looks == null ? List.of() : looks.shelf; }
    private int pages() { return Math.max(1, (shelf().size() + PAGE - 1) / PAGE); }

    private Look picked() {
        for (Look look : shelf()) if (look.id().equals(pick)) return look;
        return shelf().isEmpty() ? null : shelf().getFirst();
    }

    private void choose(int at) {
        pick = shelf().get(at).id();
        page = at / PAGE;
        trouble = "";
        offer = null;
    }

    private void turn(int way) {
        int to = Math.clamp(page + way, 0, pages() - 1);
        if (to != page) choose(to * PAGE);
    }

    @Override
    public boolean key(Key key) {
        int step = switch (key) {
            case DOWN -> 2;
            case UP -> -2;
            case RIGHT -> 1;
            case LEFT -> -1;
            default -> 0;
        };
        Look look = picked();
        if (look == null || busy || !now.live() && key == Key.ENTER) return false;
        if (step != 0) {
            int to = shelf().indexOf(look) + step;
            if (to >= 0 && to < shelf().size()) choose(to);
            return arrows = true;
        }
        if (key == Key.ENTER && arrows) {
            press(look);
            return true;
        }
        if (key == Key.TAB) arrows = false;
        return false;
    }

    private Map<String, String> outfit() {
        if (data.me() == null) return Map.of();
        if (slot == null || worn != data.me()) return data.me().look();
        Map<String, String> out = new HashMap<>(data.me().look());
        if (item == null) out.remove(slot);
        else out.put(slot, item);
        return out;
    }

    private boolean owned(Look look) { return look.owned() || bought.contains(look.id()); }
    private boolean wearing(Look look) { return look.id().equals(outfit().get(look.kind())); }
    private boolean pays() { return data.me() != null && data.me().coins() != null; }

    private void press(Look look) {
        if (owned(look)) {
            String next = wearing(look) ? null : look.id();
            send(Asks.wear(look.kind(), next), () -> {
                worn = data.me();
                slot = look.kind();
                item = next;
            });
        } else if (missing(look) > 0) trouble = "";
        else if (!look.onSale() || !pays()) offer = null;
        else if (offer == null) offer = look;
        else if (offer.equals(look)) send(Asks.buy(offer.id(), offer.revision(), offer.price()), () -> {
            bought.add(look.id());
            refresh.run();
        });
    }

    private long missing(Look look) { return !pays() || look.price() == null ? 0 : look.price() - data.me().coins(); }

    private void send(Wire.Action action, Runnable done) {
        busy = true;
        trouble = "";
        asks.ask(action, refusal -> {
            busy = false;
            offer = null;
            if (refusal == null) done.run();
            else trouble = Asks.reason(refusal);
            ui.invalidate();
        });
    }

    @Override
    public Node build(Ui ui) {
        this.ui = ui;
        now = door.now();
        data = now.data();
        if (!now.live() || !pays() || offer != null && !offer.onSale()) offer = null;
        looks = Looks.now();
        version = faces.version();
        faces.paint();
        page = Math.min(page, pages() - 1);
        Parts parts = new Parts(ui);
        Theme t = ui.theme();
        Node window = parts.window(448, 248, parts.tabs().at(10, 6));
        if (!now.known()) return window.with(Where.of(now).block(ui, door).at(LEFT, TOP).size(EDGE - LEFT, 3 * TALL + 2 * GAP));
        Where.foot(window, ui, door);
        if (pays()) {
            Node purse = parts.purse(data.me().coins());
            window.with(purse.at(EDGE - purse.wide(), 10));
        }
        if (looks == null && now.live() && (data.me() == null || pays())) return window.with(parts.loading().width(EDGE - LEFT).at(LEFT, TOP));
        Look look = picked();
        if (look == null) return window.with((now.live() ? new Where("The shop isn't open yet", "") : Where.of(now)).block(ui, door).at(LEFT, TOP).size(EDGE - LEFT, 3 * TALL + 2 * GAP));
        window.with(large(parts, t, look).at(LEFT, TOP));
        Node shelves = Node.stack().at(RIGHT, TOP).size(EDGE - RIGHT, 3 * TALL + 2 * GAP).key("shelf").roll(way -> turn(-way));
        for (int i = page * PAGE; i < Math.min(shelf().size(), (page + 1) * PAGE); i++) {
            int at = i - page * PAGE;
            shelves.with(cell(parts, t, shelf().get(i), i, shelf().get(i) == look).key("look " + at).at(at % 2 * (WIDE + GAP), at / 2 * (TALL + GAP)));
        }
        return window.with(shelves);
    }

    private String account() {
        if (data.access() == null || data.access().accounts() == null || data.access().accounts().isEmpty()) return null;
        return data.access().accounts().getFirst().uuid();
    }

    private String name() {
        return data.self() != null ? data.self().name() : account() == null ? "You" : data.access().accounts().getFirst().name();
    }

    private Node large(Parts parts, Theme t, Look look) {
        Worn tried = Worn.of(outfit()).with(look);
        boolean has = owned(look), on = wearing(look);
        String state = on ? "Worn" : has ? "Yours" : "";
        Node side = Node.stack().size(SIDE, 3 * TALL + 2 * GAP).key("large").paint(p -> {
            tried.head(p, faces, account(), (SIDE - HEAD) / 2, 8, HEAD, 1);
            tried.middle(p, name(), SIDE, 76, SIDE - 6, 2, ui.type());
            if (tried.title() != null) middle(p, SIDE, tried.title().words(), 96, t.soft);
            middle(p, SIDE, look.text(), 114, Theme.TEXT);
            middle(p, SIDE, state, 126, t.quiet);
            middle(p, SIDE, trouble, 162, Theme.DANGER);
        });
        pager(side, parts);
        if (state.isEmpty() && look.price() != null && pays()) side.with(price(parts.purse(look.price()), SIDE, 125));
        Node act;
        if (offer != null && !has) act = Node.row(parts.button("Yes, buy", null, Parts.Kind.MAIN, () -> press(look)), parts.button("No", null, Parts.Kind.PLAIN, () -> offer = null)).gap(4);
        else act = parts.button(on ? "Take off" : has ? "Wear" : "Buy", null, on ? Parts.Kind.PLAIN : Parts.Kind.MAIN, () -> press(look));
        if (!has && !pays()) return side;
        if (!now.live()) act.lock("Not connected");
        long missing = has ? 0 : missing(look);
        if (busy) (offer != null && !has ? act.kids().getFirst() : act).busy();
        else if (missing > 0) {
            act.lock("Too expensive");
            if (trouble.isEmpty()) {
                Node amount = parts.purse(missing);
                int words = ui.type().width("to go", false);
                side.with(price(Node.row(amount, Node.text("to go", t.quiet).at(amount.wide() + 4, 1)).size(amount.wide() + 3 + words, 10), SIDE, 161));
            }
        }
        side.with(centred(act).at(0, 138));
        return side;
    }

    private void pager(Node side, Parts parts) {
        if (pages() < 2) return;
        Node dots = Node.stack().size(pages() * 9 + 8, 19).paint(p -> {
            for (int i = 0; i < pages(); i++) parts.step(p, 5 + i * 9, 6, 7, i == page);
        });
        side.with(centred(parts.bar(parts.key(Icon.BACK, "Earlier looks", false, () -> choose(Math.floorMod(page - 1, pages()) * PAGE)), dots,
            parts.key(Icon.TO_EAST, "More looks", false, () -> choose((page + 1) % pages() * PAGE)))).at(0, 3 * TALL + 2 * GAP - 21));
    }

    private static Node price(Node node, int room, int y) { return node.at((room - node.wide()) / 2, y); }
    private static Node centred(Node node) { return Node.column(node).width(SIDE).center(); }

    private static void middle(Paint p, int wide, String text, int y, int color) {
        int taken = Math.min(wide, p.width(text)) - 1;
        if (!text.isEmpty()) p.text(text, (wide - taken) / 2, y, wide, color);
    }

    private Node cell(Parts parts, Theme t, Look look, int at, boolean on) {
        boolean has = owned(look), here = wearing(look);
        Node cell = Node.stack().size(WIDE, TALL).says(look.text(), "Look", here ? "worn" : has ? "yours" : look.price() == null ? "" : look.price().toString(), "").act(() -> {
            if (!busy) choose(at);
        });
        Worn alone = Worn.NOTHING.with(look);
        cell.paint(p -> {
            boolean hot = ui.hovered(cell);
            p.box(0, 0, WIDE, TALL).cut(3).fill(Color.alpha(t.ink, .55)).ring(on ? t.a : hot ? t.trimLit : t.trim, on ? t.b : hot ? t.trimLit : t.trim);
            if (hot) parts.ground(p, 1, 1, WIDE - 2, TALL - 2, false);
            if (look.kind().equals("frame")) alone.head(p, faces, account(), (WIDE - 16) / 2, 14, 16, 1);
            else if (look.words().isEmpty()) alone.middle(p, name(), WIDE, 15, WIDE - 16, 2, ui.type());
            else {
                alone.middle(p, name(), WIDE, 13, WIDE - 16, 1, ui.type());
                middle(p, WIDE, look.words(), 25, t.soft);
            }
            if (here) p.mark(Icon.TICK, (WIDE - Icon.TICK.wide) / 2, 43, t.icon(Icon.TICK.hue));
            else if (has) middle(p, WIDE, "Yours", 43, t.quiet);
            if (ui.focused(cell)) p.focus(3, 3, WIDE - 6, TALL - 6);
        });
        if (has || look.price() == null || !pays()) return cell;
        return cell.with(price(parts.purse(look.price()), WIDE, 42));
    }
}
