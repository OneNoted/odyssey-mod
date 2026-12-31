package odyssey.preview;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import odyssey.hud.Around;
import odyssey.hud.Goals;
import odyssey.hud.Hud;
import odyssey.hud.HudView;
import odyssey.hud.Tracked;
import odyssey.level.LevelView;
import odyssey.level.Progress;
import odyssey.level.QuestsView;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Library;
import odyssey.lookup.LookupView;
import odyssey.lookup.Results;
import odyssey.map.MapView;
import odyssey.map.Painted;
import odyssey.map.Pins;
import odyssey.map.Worker;
import odyssey.map.WorldMap;
import odyssey.net.Model;
import odyssey.net.Standing;
import odyssey.settings.SettingsView;
import odyssey.sidebar.Bookmarks;
import odyssey.sidebar.Box;
import odyssey.sidebar.SidebarView;
import odyssey.ui.Host;
import odyssey.ui.Icon;
import odyssey.ui.Icon;
import odyssey.ui.Key;
import odyssey.ui.Theme;
import odyssey.ui.Tray;
import odyssey.ui.Type;
import odyssey.ui.Ui;

public final class Preview {
    public record Shot(Ui ui, int width, int height) {}

    private record Scene(Consumer<Stage> play, float at) {}

    private static final Map<String, Scene> SCENES = new TreeMap<>(Map.ofEntries(
        Map.entry("settings", new Scene(stage -> stage.hover("Roles"), 1)),
        Map.entry("settings-search", new Scene(stage -> stage.ui.type("so"), 1)),
        Map.entry("settings-menu", new Scene(stage -> stage.press("Sound"), 1)),
        Map.entry("lookup", new Scene(stage -> stage.lookup("", 70, 105), 1)),
        Map.entry("lookup-large", new Scene(stage -> {
            stage.lookup("mythic bow", 70, 45);
            stage.press("Larger");
        }, 1)),
        Map.entry("lookup-map", new Scene(stage -> stage.lookup("old mill", 50, 45), 1)),
        Map.entry("level", new Scene(stage -> stage.level(Invented.progress()), 1.2f)),
        Map.entry("level-early", new Scene(stage -> {
            stage.living = false;
            stage.level(Invented.progress());
        }, 1.2f)),
        Map.entry("level-next", new Scene(stage -> stage.level(Invented.progress()).press("Level 40"), 1.2f)),
        Map.entry("quests", new Scene(stage -> stage.quests(Errands.day()), 1.2f)),
        Map.entry("quests-wordy", new Scene(stage -> stage.quests(Errands.wordy()), 1.2f)),
        Map.entry("quests-old", new Scene(stage -> stage.quests(Errands.day().standing(Standing.UNREACHABLE, "As of 14:05")), 1.2f)),
        Map.entry("quests-swap", new Scene(stage -> stage.quests(Errands.morning(false)).press("Finish 3 world events"), 1.2f)),
        Map.entry("quests-weekly", new Scene(stage -> stage.quests(Errands.day()).press("Finish 8 lootruns"), 1.2f)),
        Map.entry("quests-none", new Scene(stage -> stage.quests(new Errands().me(new odyssey.net.Model.Me(null, null, null, null, null, null, null, null, Map.of()))), 1.2f)),
        Map.entry("sidebar", new Scene(stage -> stage.sidebar(""), 1)),
        Map.entry("sidebar-hover", new Scene(stage -> stage.sidebar("").point(330, 64), 1)),
        Map.entry("sidebar-words", new Scene(stage -> {
            stage.sidebar("am bow lvl>10 -fire").sidebar.find();
            stage.frame(.6f);
        }, 1)),
        Map.entry("sidebar-example", new Scene(stage -> {
            stage.sidebar("").sidebar.find();
            stage.frame(.6f);
        }, 1)),
        Map.entry("sidebar-sum", new Scene(stage -> {
            stage.sidebar("45*64+12").sidebar.find();
            stage.frame(.6f);
        }, 1)),
        Map.entry("sidebar-emeralds", new Scene(stage -> {
            stage.sidebar("835904e").sidebar.find();
            stage.frame(.6f);
        }, 1)),
        Map.entry("sidebar-amounts", new Scene(stage -> {
            stage.sidebar("16x boots").sidebar.find();
            stage.frame(.6f);
        }, 1)),
        Map.entry("sidebar-search", new Scene(stage -> stage.sidebar("bow"), 1)),
        Map.entry("sidebar-bookmarks", new Scene(stage -> {
            stage.sidebar("");
            for (String name : new String[] {"Ambersong", "Emberfall", "Boots 10-12", "Frostbite"}) stage.pin(name);
            stage.frame(.5f);
        }, 1)),
        Map.entry("sidebar-folded", new Scene(stage -> {
            stage.sidebar("").room.container = new Box(110, 24, 330, 222);
            stage.room.version++;
        }, 1)),
        Map.entry("settings-contrast", new Scene(stage -> stage.ui.theme(new Theme(0xFF4F7DF3, 0xFFC4D7FF, true)), 1)),
        Map.entry("parts-press", new Scene(stage -> {
            stage.ui.open(new PartsView(), 0);
            stage.point(60, 70);
            stage.ui.press();
        }, 1)),
        Map.entry("hud", new Scene(stage -> stage.hud(false), 1)),
        Map.entry("hud-arrange", new Scene(stage -> {
            stage.hud(true);
            stage.point(60, 40);
        }, 1)),
        Map.entry("hud-magnet", new Scene(stage -> {
            stage.hud(true);
            stage.point(60, 20);
            stage.ui.press();
            stage.point(228, 163);
        }, 1)),
        Map.entry("hud-room", new Scene(stage -> {
            stage.hud(true);
            stage.point(60, 20);
            stage.ui.press();
            stage.point(400, 34);
        }, 1)),
        Map.entry("hud-hidden", new Scene(stage -> {
            stage.hud(true);
            stage.keys(Key.TAB, Key.TAB, Key.DELETE, Key.TAB);
        }, 1)),
        Map.entry("hud-quest", new Scene(stage -> stage.pinned(Errands.raids(1, "open")), 1)),
        Map.entry("hud-quest-done", new Scene(stage -> stage.pinned(Errands.raids(2, "paid")), 1)),
        Map.entry("things", new Scene(stage -> stage.ui.open(new ThingsView(), 0), 1)),
        Map.entry("marks", new Scene(stage -> stage.ui.open(new MarksView(), 0), 1)),
        Map.entry("map", new Scene(stage -> stage.map(0, 0, -99), 1)),
        Map.entry("map-at", new Scene(stage -> stage.map(Integer.getInteger("at.x", 0), Integer.getInteger("at.z", -3000), Double.parseDouble(System.getProperty("at.far", "-3"))), 1)),
        Map.entry("map-guilds", new Scene(stage -> {
            Stage.guilds = true;
            stage.map(-700, -2420, -2.2);
            stage.point(150, 120);
        }, 1)),
        Map.entry("map-tabs", new Scene(stage -> {
            odyssey.settings.Settings.MAP_LIST.write("open,caves,gathering");
            Stage.guilds = Stage.every = true;
            stage.map(-700, -2420, -2.2);
            odyssey.settings.Settings.MAP_LIST.write("shut,gathering");
            stage.point(370, 74);
            stage.settle(0);
        }, 1)),
        Map.entry("map-own", new Scene(stage -> {
            Stage.guilds = true;
            stage.map(-700, -2420, -2.2);
            WorldMap.own("c");
            stage.settle(0);
        }, 1)),
        Map.entry("map-list", new Scene(stage -> {
            odyssey.settings.Settings.MAP_LIST.write("open,caves,gathering");
            Stage.guilds = true;
            stage.map(-700, -2420, -2.2);
            odyssey.settings.Settings.MAP_LIST.write("shut,gathering");
            stage.point(370, 66);
            stage.settle(.5f);
        }, 1)),
        Map.entry("map-start", new Scene(stage -> stage.start(-880, -2010), 1)),
        Map.entry("map-resting", new Scene(stage -> {
            stage.map(-600, -2300, -1.6);
            stage.ui.type("mine");
            stage.frame(.4f);
            stage.point(360, 71);
        }, 1)),
        Map.entry("map-near", new Scene(stage -> {
            stage.map(-600, -2300, -.6);
            stage.click(250, 130);
        }, 1)),
        Map.entry("map-search", new Scene(stage -> {
            stage.map(-600, -2300, -1.6);
            stage.ui.type("mine");
        }, 1)),
        Map.entry("parts", new Scene(stage -> stage.ui.open(new PartsView(), 0), 1))));

    private Preview() {}

    public static final class Stage implements Host {
        public final Ui ui;
        private final Type type;
        private final int width, height, scale;
        private final boolean still;
        private static Painted land;
        private static WorldMap.Player player;
        private static boolean guilds;
        static boolean every;
        private String clipboard = "";
        public boolean closed, plain, living = true;
        public String asked = "";
        public Room room;
        public SidebarView sidebar;
        private final Shapes shapes;

        public Stage(Type type, int scale, int main, int accent, boolean still) { this(type, scale, main, accent, still, 480, 270); }

        public Stage(Type type, int scale, int main, int accent, boolean still, int wide, int high) {
            this.type = type;
            this.scale = scale;
            this.still = still;
            shapes = new Shapes(16 * scale);
            width = wide * scale;
            height = high * scale;
            ui = new Ui(this, new Theme(main, accent, false));
            ui.open(new SettingsView(() -> {}), 0);
            frame(0);
        }

        void pinned(Model.Quest quest) {
            Model.Me was = Model.current().me();
            Hud hud = hud(false);
            Model.accept(new Model.Me(null, null, null, null, null, null, null, null, List.of(quest), null));
            Tracked.keep(quest.id());
            hud.tick(new Around());
            new Hud(null);
            Tracked.keep(null);
            Model.accept(was == null ? new Model.Me(null, null, null, null, null, null, null, null, null, null) : was);
        }

        public Hud hud(boolean arrange) {
            if (Library.snapshot().catalogue() == null) Library.show(Invented.catalogue());
            Pins.all().forEach(Pins::remove);
            Goals.all().forEach(Goals::toggle);
            Catalogue all = Library.snapshot().catalogue();
            int home = 0;
            while (!all.name(home).equals("Amber 1")) home++;
            Catalogue.Source middle = all.details(home).sources().getFirst();
            int x = middle.x(), z = middle.z();
            Pins.add(new Pins.Pin("Old Mill", x + 840, 60, z + 580, 0xFFC4D7FF));
            Pins.add(new Pins.Pin("Camp", x + 100, 60, z - 360, 0xFF7CF58A));
            Goals.toggle(new Goals.Goal("Boots 60-65", List.of(new Goals.Need("Amber Ingot", 7), new Goals.Need("Kelp String", 14))));
            Hud hud = new Hud(null);
            hud.tick(new Around());
            Around around = new Around();
            around.x = x;
            around.y = 67;
            around.z = z;
            around.yaw = -120;
            around.carried = Map.of("amber ingot", 7, "kelp string", 5);
            hud.tick(around);
            Pins.all().forEach(Pins::remove);
            Goals.all().forEach(Goals::toggle);
            HudView view = new HudView(hud, new HudView.Outside() {
                @Override
                public List<odyssey.hud.Box> taken() { return List.of(new odyssey.hud.Box(149 * scale, 202 * scale, 182 * scale, 68 * scale), new odyssey.hud.Box(149 * scale, 2 * scale, 182 * scale, 46 * scale), new odyssey.hud.Box(0, 150 * scale, 160 * scale, 80 * scale)); }

                @Override
                public int scale() { return scale; }

                @Override
                public List<odyssey.hud.Other> others() { return List.of(new odyssey.hud.Other("Another mod: Its list", new odyssey.hud.Box(380 * scale, 140 * scale, 90 * scale, 40 * scale))); }

                @Override
                public void done() {}

                @Override
                public void settings(String about) { asked = about; }
            });
            ui.calm();
            ui.open(view, 0);
            if (arrange) view.shown();
            frame(0);
            return hud;
        }

        public Stage sidebar(String query) { return sidebar(query, box -> {}); }

        public Stage sidebar(String query, Consumer<Room> furnish) {
            library();
            Results.typed(query);
            room = new Room(width / scale, height / scale, "Ambersong", "§5Brambletide \uE042", "", "\uDB3F\uDFFFUnidentified Emberfall", "§fOak Plank§6 [§e✫§8✫✫§6]", "Emerald", "Cindersong", "", "Frostreach", "§fOak Plank§6 [§e✫✫§8✫§6]", "§fIron Bar", "Dusksong [84%]");
            try {
                Path file = Files.createTempDirectory("bookmarks").resolve("bookmarks.txt");
                sidebar = new SidebarView(new Bookmarks(file, problem -> {}));
            } catch (IOException full) {
                throw new UncheckedIOException(full);
            }
            furnish.accept(room);
            sidebar.enter(room);
            ui.calm();
            ui.open(sidebar, 0);
            frame(0);
            return this;
        }

        public void pin(String name) { sidebar.pin(Library.find(name)); }

        public static void library() {
            if (Library.snapshot().catalogue() == null) Library.show(System.getProperty("lookup") == null ? Invented.catalogue() : read(Path.of(System.getProperty("lookup"))));
            if (land == null) land = Invented.land();
            WorldMap.begin(land, player);
            WorldMap.owned(guilds ? Invented.owners() : odyssey.map.Owners.NONE);
            guilds = false;
            if (System.getProperty("owners") != null) try {
                WorldMap.owned(odyssey.map.Owners.read(Files.readString(Path.of(System.getProperty("owners")))));
            } catch (IOException missing) {
                throw new UncheckedIOException(missing);
            }
            if (System.getProperty("land") != null) odyssey.map.Terrain.preview(Path.of(System.getProperty("land")));
            player = null;
        }

        void settle(float now) {
            frame(now);
            for (int i = 0; i < 2000 && ui.chart() != null && !WorldMap.get().drawn(); i++) {
                Worker.finish();
                frame(now);
            }
            frame(now);
        }

        void start(double x, double z) {
            player = new WorldMap.Player() {
                @Override
                public boolean here() { return true; }
                @Override
                public double x() { return x; }
                @Override
                public double z() { return z; }
                @Override
                public float yaw() { return 135; }
            };
            map(0, 0, -99);
        }

        public void map(double x, double z, double far) {
            library();
            Map<String, java.util.function.Supplier<Ui.View>> tabs = new java.util.LinkedHashMap<>();
            for (String name : every ? new String[] {"Home", "Level", "Quests", "Shop", "Lookup", "Map", "Settings"} : new String[] {"Lookup", "Map", "Settings"}) tabs.put(name, MapView::new);
            every = false;
            ui.tabs(tabs);
            ui.open(new MapView(), 0);
            settle(0);
            if (far > -20) WorldMap.get().view.fly(x, z, far, -9);
        }

        public void lookup(String query, int x, int y) {
            library();
            Map<String, java.util.function.Supplier<Ui.View>> tabs = new java.util.LinkedHashMap<>();
            for (String tab : new String[] {"Home", "Level", "Quests", "Shop", "Lookup", "Map", "Settings"}) tabs.put(tab, () -> new LookupView(query));
            ui.tabs(tabs);
            ui.open(new LookupView(query), 0);
            frame(0);
            ui.focusNext("query");
            ui.invalidate();
            frame(.1f);
            point(x, y);
            settle(.4f);
        }

        public Stage quests(Errands all) { return page(new QuestsView(all, all)); }
        public Stage level(Progress progress) { return level(progress, new Errands()); }
        Stage level(Progress progress, Errands door) { return page(new LevelView(() -> progress, door)); }

        private Stage page(Ui.View view) {
            Map<String, java.util.function.Supplier<Ui.View>> tabs = new java.util.LinkedHashMap<>();
            for (String tab : new String[] {"Home", "Level", "Quests", "Shop", "Lookup", "Map", "Settings"}) tabs.put(tab, () -> view);
            ui.tabs(tabs);
            ui.open(view, 0);
            frame(0);
            return this;
        }

        private static Catalogue read(Path file) {
            try (InputStream in = Files.newInputStream(file)) {
                return Catalogue.read(in);
            } catch (IOException missing) {
                throw new UncheckedIOException(missing);
            }
        }

        public void frame(float now) { ui.frame(now, width, height, scale, still, plain); }

        public Stage point(double x, double y) {
            ui.point((x + (width / scale - 448) / 2) * scale, (y + (height / scale - 248) / 2) * scale);
            frame(.4f);
            return this;
        }

        public void click(double x, double y) {
            point(x, y);
            ui.press();
            frame(.4f);
            ui.release();
            frame(.4f);
        }

        public Stage hover(String name) {
            frame(.4f);
            int[] at = ui.aim(name);
            frame(.4f);
            ui.point(at[0], at[1]);
            frame(.4f);
            return this;
        }

        public Stage press(String name) {
            hover(name);
            ui.press();
            ui.release();
            frame(.4f);
            return this;
        }

        public void keys(Key... keys) {
            for (Key key : keys) {
                ui.key(key, false, false);
                frame(.4f);
            }
        }

        @Override
        public boolean living() { return living; }

        @Override
        public Type type() { return type; }

        @Override
        public Tray tray() { return shapes; }

        @Override
        public String clipboard() { return clipboard; }

        @Override
        public void clipboard(String text) { clipboard = text; }

        @Override
        public void close() { closed = true; }
    }

    public static Shot shot(String name, Type type, int scale, int main, int accent) { return shot(name, type, scale, main, accent, -1); }

    private static Shot shot(String name, Type type, int scale, int main, int accent, float moment) {
        boolean big = name.endsWith("-big");
        if (big) name = name.substring(0, name.length() - 4);
        if (name.endsWith("-wide")) return shot(name.substring(0, name.length() - 5), new Wider(type), scale, main, accent, moment);
        Scene scene = HomeScenes.ALL.containsKey(name) ? new Scene(HomeScenes.ALL.get(name), 1) : SCENES.get(name);
        if (scene == null) throw new IllegalArgumentException("No screen is called " + name + ". Try " + String.join(", ", SCENES.keySet()) + ".");
        Stage stage = new Stage(type, scale, main, accent, false, Integer.getInteger("w", big ? 672 : 480), Integer.getInteger("h", big ? 422 : 270));
        scene.play.accept(stage);
        float at = moment >= 0 ? moment : scene.at;
        if (at > .4f) stage.frame(.4f);
        stage.frame(at);
        return new Shot(stage.ui, stage.width, stage.height);
    }

    public static void main(String[] args) throws IOException {
        odyssey.net.Wire.preview(Files.readString(Path.of("../protocol/v3/frames.json")));
        Path out = Path.of(args[1]);
        int main = Integer.parseInt(args[3].substring(1), 16) | 0xFF000000, accent = Integer.parseInt(args[4].substring(1), 16) | 0xFF000000;
        Letters letters = Letters.game(Path.of(args[2]));
        Gl gl = new Gl(letters.pages);
        Files.createDirectories(out);
        List<CompletableFuture<Void>> writes = new ArrayList<>();
        for (int scale = Integer.getInteger("scale", 1); scale <= Integer.getInteger("scale", 4); scale++) {
            Shot shot = shot(args[0], letters, scale, main, accent, args.length > 5 ? Integer.parseInt(args[5]) / 1000f : -1);
            for (boolean bright : new boolean[] {true, false}) {
                ByteBuffer pixels = gl.draw(shot.ui, shot.width, shot.height, bright);
                Path file = out.resolve("%s%s-%s-%d.png".formatted(args[0], args.length > 5 ? "@" + args[5] : "", bright ? "bright" : "dark", scale));
                writes.add(CompletableFuture.runAsync(() -> {
                    try {
                        Gl.png(file, pixels, shot.width, shot.height);
                    } catch (IOException failed) {
                        throw new java.io.UncheckedIOException(failed);
                    }
                }));
            }
        }
        writes.forEach(CompletableFuture::join);
        System.out.println(out.toAbsolutePath().normalize() + "/" + args[0] + "-*.png");
    }
}
