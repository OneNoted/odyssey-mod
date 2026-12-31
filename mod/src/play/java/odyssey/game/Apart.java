package odyssey.game;

import java.util.ArrayList;
import java.util.List;
import odyssey.platform.Client;
import odyssey.settings.Settings;
import odyssey.ui.Motion;
import odyssey.ui.Quads;
import odyssey.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

public final class Apart {
    private static final String[] NAMES = {"the page", "the sidebar", "the HUD"};
    private static final int PINNED = 3 << 21, FACE = 1 << 13;
    private static final float RECENT = .5f;

    private record Piece(String on, int kind, boolean text, boolean solid, int from, int x0, int y0, int x1, int y1) {
        private int wide(Piece o) { return Math.min(x1, o.x1) - Math.max(x0, o.x0); }
        private int tall(Piece o) { return Math.min(y1, o.y1) - Math.max(y0, o.y0); }
        private boolean meets(Piece o) { return wide(o) > 1 && tall(o) > 1; }
        private boolean covers(Piece a, Piece b) { return x0 <= Math.max(a.x0, b.x0) + 1 && y0 <= Math.max(a.y0, b.y0) + 1 && x1 >= Math.min(a.x1, b.x1) - 1 && y1 >= Math.min(a.y1, b.y1) - 1; }
        private boolean blurs(Piece o) { return y0 == o.y0 && y1 == o.y1 ? from != o.from && Math.abs(x0 - o.x0) * 8 < (y1 - y0) * 1.9 : wide(o) * 20 > 9 * Math.min(x1 - x0, o.x1 - o.x0) && tall(o) * 20 > 9 * Math.min(y1 - y0, o.y1 - o.y0); }
        private String at() { return on + " at " + x0 + "," + y0 + " to " + x1 + "," + y1; }
    }

    private Apart() {}

    public static String tip(int id) { return id < 0 ? "nothing" : Tips.of(id).getClass().getName(); }
    public static int[] tips(int from, int to) {
        int ours = 0, theirs = 0, bad = 0;
        for (int id = from; id < to; id++) try {
            var stack = Tips.of(id);
            if (net.minecraft.client.gui.screens.Screen.getTooltipFromItem(Minecraft.getInstance(), stack).isEmpty()) throw new IllegalStateException("no lines");
            if (stack.getClass().getName().startsWith("com.wynntils")) theirs++;
            else ours++;
        } catch (RuntimeException failed) {
            if (bad++ < 5) System.out.println("[play] " + odyssey.lookup.Library.snapshot().catalogue().name(id) + " has no tooltip: " + failed);
        }
        return new int[] {ours, theirs, bad};
    }

    public static void wynncraft(boolean there) {
        if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("wynntils")) return;
        try {
            Object connection = Class.forName("com.wynntils.core.components.Managers").getField("Connection").get(null);
            var state = connection.getClass().getDeclaredField("connectionState");
            state.setAccessible(true);
            state.set(connection, state.getType().getEnumConstants()[there ? 2 : 0]);
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
    }

    public static boolean shortened() {
        try {
            var told = Tips.class.getDeclaredField("told");
            told.setAccessible(true);
            return told.getBoolean(null);
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
    }

    public static Class<?> sidebarClass() { return Sidebar.class; }

    public static boolean drawn(int surface) {
        Stage stage = Stage.at(surface);
        return stage.ui().view() != null && Math.abs(stage.now() - stage.ui().frame().getFloat(0)) < RECENT;
    }

    public static boolean sidebar() { return drawn(1) && Settings.SIDEBAR.get() && pieces(1).stream().anyMatch(piece -> piece.kind == Quads.TILE); }
    public static int hud() { return drawn(2) ? pieces(2).size() : 0; }

    public static String clash() {
        List<Piece> hud = drawn(2) ? pieces(2) : List.of(), notice = notice(), over = new ArrayList<>();
        boolean container = Client.shown() instanceof AbstractContainerScreen<?>;
        List<Piece> sidebar = container && drawn(1) ? pieces(1) : List.of(), page = Client.shown() instanceof StageScreen && !Stage.hud().open() && drawn(0) ? pieces(0) : List.of();
        over.addAll(outside());
        over.addAll(loose(sidebar));
        over.addAll(notice);
        for (Piece top : over) for (Piece below : hud) if (top.meets(below)) return top.at() + " lies on " + below.at();
        for (Piece top : loose(sidebar)) for (Piece below : notice) if (top.meets(below)) return top.at() + " lies on " + below.at();
        for (List<Piece> one : List.of(hud, sidebar, notice, page)) {
            String found = blurred(one);
            if (!found.isEmpty()) return found;
        }
        return "";
    }

    private static boolean dragging(int surface) {
        Object view = Stage.at(surface).ui().view();
        for (var field : view == null ? new java.lang.reflect.Field[0] : view.getClass().getDeclaredFields()) try {
            field.setAccessible(true);
            if (field.getName().equals("dragged") && field.getInt(view) >= 0 || field.getName().equals("drag") && field.get(view) != null) return true;
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
        return false;
    }

    private static List<Piece> loose(List<Piece> all) {
        List<Piece> out = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            Piece piece = all.get(i);
            boolean held = piece.solid;
            for (int j = 0; j < i && !held; j++) held = all.get(j).solid && all.get(j).covers(piece, piece);
            if (!held) out.add(piece);
        }
        return out;
    }

    private static String blurred(List<Piece> all) {
        for (int i = 0; i < all.size(); i++) for (int j = i + 1; all.get(i).text && j < all.size(); j++) {
            Piece below = all.get(i), top = all.get(j);
            if (!top.text || !top.blurs(below)) continue;
            boolean apart = false;
            for (int k = i + 1; k < j && !apart; k++) apart = all.get(k).solid && all.get(k).covers(below, top);
            if (!apart) return "text of " + top.at() + " lies on text of " + below.at();
        }
        return "";
    }

    private static List<Piece> notice() {
        if (!Rewards.showing()) return List.of();
        try {
            var under = Rewards.class.getDeclaredField("UNDER");
            var dot = Rewards.class.getDeclaredField("dot");
            under.setAccessible(true);
            dot.setAccessible(true);
            int[] at = new int[4];
            String[] names = {"left", "top", "right", "bottom"};
            for (int i = 0; i < 4; i++) {
                var side = odyssey.level.Dots.class.getDeclaredField(names[i]);
                side.setAccessible(true);
                at[i] = side.getInt(under.get(null));
            }
            int s = dot.getInt(null);
            return at[2] <= at[0] || at[3] <= at[1] ? List.of() : List.of(new Piece("a notice", -1, false, true, 0, at[0] * s, at[1] * s, at[2] * s, at[3] * s));
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
    }

    private static List<Piece> outside() {
        Minecraft mc = Minecraft.getInstance();
        int s = mc.getWindow().getGuiScale(), w = mc.getWindow().getWidth(), h = mc.getWindow().getHeight();
        List<Piece> out = new ArrayList<>();
        if (Client.shown() instanceof AbstractContainerScreen<?> screen) for (var box : Slots.body(screen)) out.add(new Piece("the open container", -1, false, true, 0, box.x() * s, box.y() * s, box.right() * s, box.bottom() * s));
        if (!(Client.shown() instanceof ChatScreen)) return out;
        double size = mc.options.chatScale().get();
        int rows = Math.min(LocalChat.lines(), Client.chat().getLinesPerPage()), line = (int) (9 * (mc.options.chatLineSpacing().get() + 1)), bottom = h - 40 * s;
        out.add(new Piece("the open chat", -1, false, true, 0, 0, bottom - (int) (rows * line * size * s), (int) ((ChatComponent.getWidth(mc.options.chatWidth().get()) + 12 * size) * s), bottom));
        out.add(new Piece("the chat's input line", -1, false, true, 0, 2 * s, h - 14 * s, w - 2 * s, h - 2 * s));
        return out;
    }

    private static List<Piece> pieces(int surface) {
        Ui ui = Stage.at(surface).ui();
        Quads q = ui.quads;
        List<Piece> out = new ArrayList<>();
        boolean dragging = dragging(surface);
        float scrolled = ui.frame().getFloat(16);
        for (int i = 0; i < q.count(); i++) {
            int kind = q.flags(i) & 7;
            if (dragging && (q.data().getInt(i * Quads.BYTES + 20) & 15) == Motion.NONE) continue;
            if (!q.visible(i) || (q.flags(i) & PINNED) != 0 && kind != Quads.TILE || kind == Quads.SOFT || kind == Quads.BACK) continue;
            int left = q.left(i), top = Math.round(q.top(i) + scrolled * q.factor(i)), x0 = Math.max(left, q.clip(i, 0)), y0 = Math.max(top, q.clip(i, 1)), x1 = Math.min(left + q.width(i), q.clip(i, 2)), y1 = Math.min(top + q.height(i), q.clip(i, 3));
            if (x1 <= x0 || y1 <= y0) continue;
            boolean box = kind == Quads.BOX;
            if (box && q.color(i, 0) >>> 24 < 16 && q.color(i, 2) >>> 24 < 16) continue;
            out.add(new Piece(NAMES[surface], kind, kind == Quads.GLYPH && (q.flags(i) & FACE) == 0 && (q.flags(i) >> 9 & 7) != 7, box && q.color(i, 0) >>> 24 > 200 && q.color(i, 1) >>> 24 > 200, q.color(i, 1), x0, y0, x1, y1));
        }
        return out;
    }
}
