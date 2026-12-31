package odyssey.preview;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Supplier;
import odyssey.lookup.LookupView;
import odyssey.map.MapView;
import odyssey.preview.Preview.Stage;
import odyssey.settings.SettingsView;
import odyssey.sidebar.Box;
import odyssey.ui.Audit;
import odyssey.ui.Key;
import odyssey.ui.Theme;
import odyssey.ui.Type;
import odyssey.ui.Ui;

public final class Screens {
    public record Size(int width, int height, int scale) {
        @Override
        public String toString() { return width + "x" + height + " at " + scale; }
    }

    public static final List<Size> SIZES = List.of(new Size(320, 240, 1), new Size(640, 480, 1), new Size(640, 480, 2), new Size(854, 480, 2), new Size(912, 512, 2), new Size(1280, 720, 3), new Size(1920, 1080, 1), new Size(1920, 1080, 4), new Size(3440, 1440, 1), new Size(3440, 1440, 6));
    private static final int MOVED = 5;
    private static final Size RESTED = new Size(1920, 1080, 4);
    private static final Map<String, Consumer<Stage>> PAGES = new LinkedHashMap<>();

    static {
        PAGES.put("settings", stage -> open(stage, () -> new SettingsView(() -> {})));
        PAGES.put("settings search", stage -> {
            open(stage, () -> new SettingsView(() -> {}));
            stage.ui.type("o");
        });
        PAGES.put("lookup", stage -> open(stage, () -> new LookupView("")));
        PAGES.put("lookup item", stage -> open(stage, () -> new LookupView("mythic bow")));
        PAGES.put("lookup long name", stage -> open(stage, () -> new LookupView("seventeen")));
        PAGES.put("lookup place", stage -> open(stage, () -> new LookupView("old mill")));
        PAGES.put("map", stage -> open(stage, () -> new MapView()));
        PAGES.put("map start", stage -> stage.start(-880, -2010));
        PAGES.put("map with every tab", stage -> {
            Stage.every = true;
            odyssey.settings.Settings.MAP_LIST.write("open,gathering");
            stage.map(-700, -2420, -2.2);
            stage.settle(0);
            odyssey.settings.Settings.MAP_LIST.write("shut,gathering");
        });
        PAGES.put("map search with every tab", stage -> {
            Stage.every = true;
            stage.map(-700, -2420, -2.2);
            stage.ui.type("mine");
        });
        PAGES.put("map search", stage -> {
            open(stage, () -> new MapView());
            stage.ui.type("mine");
        });
        PAGES.put("sidebar", stage -> stage.sidebar(""));
        PAGES.put("sidebar search", stage -> stage.sidebar("bow"));
        PAGES.put("sidebar sum", stage -> {
            stage.sidebar("835904e+3stx/7").sidebar.find();
            stage.settle(0);
        });
        PAGES.put("sidebar amounts", stage -> {
            stage.sidebar("64x boots").sidebar.find();
            stage.settle(0);
        });
        PAGES.put("sidebar bookmarks", stage -> {
            stage.sidebar("");
            for (String name : List.of("Ambersong", "Boots 10-12", "Emberfall")) stage.pin(name);
        });
        PAGES.put("sidebar folded", stage -> {
            stage.sidebar("", room -> room.container = new Box(8, 8, stage.ui.wide() - 38, stage.ui.high() - 16));
            stage.sidebar.find();
            stage.settle(0);
        });
        PAGES.put("level", stage -> stage.level(Invented.progress()));
        PAGES.put("quests", stage -> stage.quests(Errands.day()));
        PAGES.put("quests over", stage -> stage.quests(Errands.over()));
        PAGES.put("quests without a connection", stage -> stage.quests(Errands.day().standing(odyssey.net.Standing.UNREACHABLE, "As of 14:05")));
        PAGES.put("quests list", stage -> stage.quests(Errands.wordy()));
        PAGES.put("level without a connection", stage -> stage.level(Invented.progress(), new Errands().standing(odyssey.net.Standing.UNREACHABLE, "As of 14:05")));
        HomeScenes.ALL.forEach(PAGES::put);
        PAGES.put("hud", stage -> stage.hud(false));
        PAGES.put("hud arrange", stage -> stage.hud(true));
    }

    private static final List<WeakReference<Object>> OPENED = new ArrayList<>();

    private Screens() {}

    public static Map<String, Long> held() throws InterruptedException {
        for (int i = 0; i < 5; i++) {
            System.gc();
            Thread.sleep(40);
        }
        Map<String, Long> out = new java.util.TreeMap<>();
        for (WeakReference<Object> one : OPENED) if (one.get() instanceof Object kept) out.merge(kept.getClass().getSimpleName(), 1L, Long::sum);
        OPENED.clear();
        return out;
    }

    private static void open(Stage stage, Supplier<Ui.View> view) {
        Stage.library();
        Map<String, Supplier<Ui.View>> tabs = new LinkedHashMap<>();
        for (String other : new String[] {"Home", "Level", "Quests", "Shop"}) tabs.put(other, view);
        tabs.put("Lookup", () -> new LookupView(""));
        tabs.put("Map", MapView::new);
        tabs.put("Settings", () -> new SettingsView(() -> {}));
        stage.ui.tabs(tabs);
        stage.ui.open(view.get(), 0);
        stage.settle(0);
    }

    private static Stage stage(Type type, Size size) { return new Stage(type, size.scale, 0xFF4F7DF3, 0xFFC4D7FF, true, size.width / size.scale, size.height / size.scale); }

    private static String pointed(Map.Entry<String, Consumer<Stage>> page, Type type) {
        Stage stage = stage(type, RESTED);
        page.getValue().accept(stage);
        float[] now = {1};
        Audit audit = new Audit(stage.ui, () -> stage.settle(now[0] += 1));
        audit.rest(3);
        return audit.said();
    }

    private static String keyed(Map.Entry<String, Consumer<Stage>> page, Type type, int row, Key... keys) {
        Stage stage = stage(type, RESTED);
        page.getValue().accept(stage);
        float[] now = {1};
        Audit audit = new Audit(stage.ui, () -> stage.settle(now[0] += 1));
        if (row >= 0) audit.rest(row == MOVED ? 0 : row);
        if (stage.sidebar != null) {
            stage.sidebar.find();
            stage.settle(now[0] += 1);
            for (int i = 0; i < 9 && !stage.ui.focus().equals("grid"); i++) stage.keys(Key.TAB);
        }
        stage.keys(keys);
        stage.settle(now[0] += 1);
        if (row == MOVED) {
            audit.rest(3);
            return audit.said();
        }
        return (stage.room == null ? "" : "opened " + stage.room.opened + "\n") + audit.picture();
    }

    private static void entered(Map.Entry<String, Consumer<Stage>> page, Type type, Consumer<String> report) {
        for (boolean inside : new boolean[] {false, true}) for (int row : new int[] {-1, 4}) {
            Walk walk = new Walk(page, type);
            if (row >= 0) walk.audit.rest(row);
            if (inside || walk.stage.sidebar != null) walk.enter();
            walk.keys(Key.DOWN, Key.DOWN, Key.RIGHT);
            String before = walk.audit.list();
            walk.keys(Key.ENTER);
            if (!before.equals(walk.audit.list())) report.accept("Enter changes which item is chosen" + (inside ? " when the list has the focus" : ""));
        }
    }

    private static void left(Map.Entry<String, Consumer<Stage>> page, Type type, Consumer<String> report) {
        Walk used = new Walk(page, type), fresh = new Walk(page, type);
        used.enter();
        used.keys(Key.DOWN, Key.DOWN);
        for (Walk one : List.of(used, fresh)) {
            one.stage.ui.point(one.stage.ui.width() / 2.0, one.stage.ui.height() / 2.0);
            one.stage.sidebar.press(false);
            one.settle();
        }
        if (used.stage.sidebar.chosen() >= 0) report.accept("after a click beside it, the keys still act on its item");
        if (!used.audit.picture().equals(fresh.audit.picture())) report.accept("after a click beside it, it still looks chosen");
    }

    private static void results(Map.Entry<String, Consumer<Stage>> page, Type type, Consumer<String> report) {
        Walk away = new Walk(page, type);
        away.keys(Key.DOWN, Key.DOWN);
        String wanted = away.audit.picture();
        Walk resting = new Walk(page, type);
        resting.audit.rest("result 4");
        resting.keys(Key.DOWN, Key.DOWN);
        if (!wanted.equals(resting.audit.picture())) report.accept("with the pointer resting on a result, two look chosen");
        for (String how : List.of("Tab", "the mouse after a key")) {
            Walk walk = new Walk(page, type);
            if (how.equals("Tab")) for (int i = 0; i < 40 && !walk.stage.ui.focus().equals("result 2"); i++) walk.keys(Key.TAB);
            else {
                walk.keys(Key.DOWN);
                walk.audit.rest("result 2");
            }
            String name = walk.audit.name("result 2");
            walk.keys(Key.ENTER);
            String opened = String.valueOf(odyssey.map.WorldMap.get().chosen());
            if (name.isEmpty() || !opened.contains(name)) report.accept("after " + how + " chose \"" + name + "\", Enter opens " + opened);
        }
    }

    private static final class Walk {
        final Stage stage;
        final Audit audit;
        private float now = 1;

        Walk(Map.Entry<String, Consumer<Stage>> page, Type type) {
            stage = stage(type, RESTED);
            page.getValue().accept(stage);
            audit = new Audit(stage.ui, this::settle);
            settle();
        }

        void settle() { stage.settle(now += 1); }

        void enter() {
            if (stage.sidebar != null) stage.sidebar.find();
            settle();
            for (int i = 0; i < 40 && !List.of("grid", "people").contains(stage.ui.focus()); i++) stage.keys(Key.TAB);
        }

        void keys(Key... keys) {
            stage.keys(keys);
            settle();
        }
    }

    public static Map<String, TreeSet<String>> look(Type type, String font) {
        Map<String, TreeSet<String>> seen = new LinkedHashMap<>();
        for (boolean contrast : new boolean[] {false, true}) for (Size size : SIZES) for (Map.Entry<String, Consumer<Stage>> page : PAGES.entrySet()) {
            if (contrast && size.scale != 4) continue;
            String where = size + font + (contrast ? ", contrast" : "");
            Consumer<String> report = problem -> seen.computeIfAbsent(page.getKey() + ": " + problem, key -> new TreeSet<>()).add(where);
            Stage stage = stage(type, size);
            if (contrast) stage.ui.theme(new Theme(0xFF4F7DF3, 0xFFC4D7FF, true));
            try {
                page.getValue().accept(stage);
            } catch (IllegalStateException | java.util.NoSuchElementException nothing) {
                if (size.width / size.scale >= 448 && size.height / size.scale >= 248) throw nothing;
            }
            for (Object one : new Object[] {stage.ui, stage.ui.view(), odyssey.map.WorldMap.known()}) if (one != null && OPENED.stream().noneMatch(old -> old.get() == one)) OPENED.add(new WeakReference<>(one));
            float[] now = {1};
            Audit audit = new Audit(stage.ui, () -> stage.settle(now[0] += 1));
            audit.look().forEach(report);
            audit.tab().forEach(report);
            if (page.getKey().equals("sidebar folded")) {
                stage.sidebar.find();
                stage.settle(now[0] += 1);
                if (!audit.has("query")) report.accept("the search does not unfold it");
                stage.keys(Key.ESCAPE);
                stage.settle(now[0] += 1);
                if (!audit.has("handle")) report.accept("Escape does not fold it again");
            } else if (size.equals(RESTED) && !contrast && audit.has("grid") | audit.has("people")) {
                for (Key[] keys : new Key[][] {{Key.DOWN, Key.DOWN, Key.RIGHT}, {Key.DOWN, Key.DOWN, Key.RIGHT, Key.ENTER}}) {
                    String away = keyed(page, type, -1, keys), resting = keyed(page, type, 4, keys);
                    if (!away.equals(resting)) report.accept("with the pointer resting on the list, the keys act on something else than it shows");
                }
            }
            if (size.equals(RESTED) && !contrast && audit.has("grid") | audit.has("people") && !page.getKey().equals("sidebar folded")) {
                String moved = keyed(page, type, MOVED, Key.DOWN, Key.DOWN), only = pointed(page, type);
                if (!moved.equals(only)) report.accept("after the mouse moves, the list says \"" + moved + "\" and not \"" + only + "\"");
            }
            if (size.equals(RESTED) && !contrast) {
                if (audit.has("grid") | audit.has("people") && !page.getKey().equals("sidebar folded")) entered(page, type, report);
                if (stage.sidebar != null && !page.getKey().equals("sidebar folded")) left(page, type, report);
                if (page.getKey().equals("map search")) results(page, type, report);
            }
            boolean beside = page.getKey().startsWith("sidebar") || page.getKey().equals("hud");
            for (int i = 0; i < 6 && !stage.closed && !beside; i++) stage.keys(Key.ESCAPE);
            if (!stage.closed && !beside) report.accept("Escape does not close it");
        }
        return seen;
    }

    public static Map<String, TreeSet<String>> read(Type type) {
        Map<String, TreeSet<String>> seen = new LinkedHashMap<>();
        for (int[] colors : new int[][] {{0xFF4F7DF3, 0xFFC4D7FF}, {0xFF1FA85A, 0xFFCFFFD8}, {0xFFB0203F, 0xFFFFD9A8}}) for (String look : List.of("", "contrast", "simple")) for (Map.Entry<String, Consumer<Stage>> page : PAGES.entrySet()) {
            if (look.equals("simple") && page.getKey().startsWith("map")) continue;
            Stage stage = stage(type, RESTED);
            stage.ui.theme(new Theme(colors[0], colors[1], look.equals("contrast")));
            stage.plain = look.equals("simple");
            page.getValue().accept(stage);
            float[] now = {1};
            Audit audit = new Audit(stage.ui, () -> stage.settle(now[0] += 1));
            for (int row = -1; row < 2; row++) {
                if (row >= 0) audit.rest(row);
                audit.faint().forEach(problem -> seen.computeIfAbsent(page.getKey() + ": " + problem, key -> new TreeSet<>()).add("#%06X %s".formatted(colors[0] & 0xFFFFFF, look)));
            }
        }
        return seen;
    }

    public static void main(String[] args) throws IOException {
        if (args.length > 0 && args[0].equals("read")) {
            Map<String, TreeSet<String>> faint = read(Letters.own());
            faint.forEach((what, where) -> System.out.println(what + "\n    " + String.join(" | ", where)));
            System.out.println(faint.size() + " problems");
            return;
        }
        boolean wide = args.length > 0 && args[0].equals("wide");
        Map<String, TreeSet<String>> seen = look(wide ? new Wider(Letters.own()) : Letters.own(), wide ? ", wide font" : "");
        seen.forEach((what, where) -> System.out.println(what + "\n    " + where.size() + ": " + String.join(" | ", where.stream().limit(4).toList())));
        System.out.println(seen.size() + " problems");
    }
}
