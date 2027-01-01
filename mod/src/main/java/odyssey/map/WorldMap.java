package odyssey.map;

import static odyssey.ui.Color.alpha;

import java.nio.file.Path;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import odyssey.lookup.Library;
import odyssey.map.Owners.Guild;
import odyssey.map.World.Land;
import odyssey.map.World.Layer;
import odyssey.map.World.Spot;
import odyssey.settings.Settings;
import odyssey.ui.Chart;
import odyssey.ui.Icon;
import odyssey.ui.Kit;
import odyssey.ui.Paint;
import odyssey.ui.Theme;
import odyssey.ui.Thing;
import odyssey.ui.Type;
import odyssey.ui.Ui;

public final class WorldMap {
    public interface Player {
        boolean here();
        double x();
        double z();
        float yaw();
    }

    public enum Tint {
        GUILD("Guild", Icon.CROWN), RESOURCES("Resources", Icon.PICK), TREASURY("Treasury", Icon.EMERALD), DEFENCES("Defences", Icon.SWORDS);

        final String label;
        final Icon icon;

        Tint(String label, Icon icon) {
            this.label = label;
            this.icon = icon;
        }
    }

    private static final long PATIENCE = 200_000, OFTEN = 2_000_000_000L;
    private static final int STEP = 8, FEW = 8, ROUND = 8, FAR = 30_000;
    private static final double NEAR = -1.125;
    public static LongSupplier clock = System::currentTimeMillis;
    private static volatile Owners owners = Owners.NONE;
    private static volatile String own = "";
    private static WorldMap only;
    private static Path folder;
    private static Player player;
    public final View view = new View();
    public final Chart chart = new Chart(view);
    private final Chart spare = new Chart(view);
    private final Supplier<Library.Snapshot> source;
    private final Set<Layer> layers = EnumSet.complementOf(EnumSet.of(Layer.GATHERING));
    private volatile World fresh;
    private volatile Sketch next;
    private volatile boolean done;
    private World world = new World(null);
    private Owners held = Owners.NONE;
    private View.Room room = new View.Room(0, 0, 1, 1, 0);
    private Words words = new Words();
    private List<String> lessons = List.of();
    public record Guide(int x, int z, int reach) {}
    private List<Guide> guides = List.of();
    private List<Pins.Pin> pins = List.of();
    private Tint tint = Tint.GUILD;
    private Sketch sketch;
    private Tiles tiles;
    private Theme theme;
    private Type type;
    private Layer pointed;
    private Spot near;
    private Object hovered, chosen;
    private String mine = "";
    private double[] stood;
    private int version = -1, taught, dot, drawn, heading;
    private long looked, second;
    private boolean stale = true, busy, overlaid, arriving, asked, aside;

    WorldMap(Supplier<Library.Snapshot> source) { this.source = source; }

    public static WorldMap get() { return only == null ? only = new WorldMap(Library::snapshot) : only; }
    public static WorldMap known() { return only; }
    public static Player player() { return player != null && player.here() ? player : null; }
    public static void owned(Owners now) { owners = now; }
    public static void own(String guild) { own = guild == null ? "" : guild; }
    public static boolean wantsLand(boolean there) { return there && Settings.MAP.get() && Settings.MAP_LAND.get(); }
    private static Terrain terrain() { return Settings.MAP_LAND.get() ? Terrain.now() : null; }
    static long now() { return clock.getAsLong() / 1000; }

    public static void start(Path pictures, Path pins, Player who, Consumer<String> problems) {
        folder = pictures;
        player = who;
        Worker.problems = problems;
        Pins.start(pins, problems);
    }

    public static void begin(Player who) {
        player = who;
        own = "";
        only = null;
    }

    public World world() { return world; }
    public Owners owners() { return held; }
    public Tiles tiles() { return tiles; }
    public Object chosen() { return chosen; }
    public Object hovered() { return hovered; }
    public Layer pointed() { return pointed; }
    public boolean shows(Layer layer) { return layers.contains(layer); }
    public boolean drawn() { return !busy && !stale && taught == lessons.size() && version >= 0 && sketch != null; }
    public boolean settled() { return drawn() && (tiles == null || tiles.settled()); }
    public Tint tint() { return tint; }
    Sketch sketch() { return sketch; }
    void arrive() { arriving = true; }

    public void forgetTexts() {
        words = new Words();
        taught = 0;
    }

    void tint(Tint by) {
        stale |= tint != by;
        tint = by;
    }

    public void show(Layer layer, boolean on) { stale |= on ? layers.add(layer) : layers.remove(layer); }

    public void point(Layer at) {
        asked = at != null;
        if (at == pointed) return;
        pointed = at;
        stale = true;
        overlaid = false;
    }

    public void choose(Object what) {
        stale |= what != chosen && (what instanceof Guild || chosen instanceof Guild);
        chosen = what;
        overlaid = false;
    }

    public boolean hover(Object what) {
        if (what == hovered) return false;
        hovered = what;
        overlaid = false;
        return true;
    }

    public void guide(List<Guide> spots) {
        if (guides.equals(spots)) return;
        guides = List.copyOf(spots);
        overlaid = false;
        if (spots.isEmpty()) return;
        double[] to = view.around(spots.stream().map(spot -> new int[] {spot.x() - spot.reach(), spot.z() - spot.reach(), spot.x() + spot.reach(), spot.z() + spot.reach()}).toList(), 900);
        view.place(to[0], to[1], to[2]);
    }

    void frame(Guild guild, double now) {
        List<Land> all = world.lands.stream().filter(land -> guild.equals(held.owner(land.name()))).toList();
        if (all.isEmpty()) return;
        double[] to = view.around(all.stream().map(land -> new int[] {land.x0(), land.z0(), land.x1(), land.z1()}).toList(), 200);
        view.show(to[0], to[1], to[2], now);
    }

    public void rest() {
        if (tiles != null) tiles.forget();
        chart.touch();
    }

    public void paint(Paint p, int x, int y, int w, int h) {
        stale |= theme == null || theme.a != p.theme.a || theme.b != p.theme.b || theme.contrast != p.theme.contrast;
        theme = p.theme;
        int[] at = p.place(x, y);
        view.room(room = new View.Room(at[0], at[1], w, h, at[1] < Kit.STRIP ? Kit.STRIP : 0));
        p.box(x, y, w, h).fill(theme.night);
        if (p.plain()) {
            String text = "The map is not available";
            p.text(text, x + Math.max(6, (w - p.width(text)) / 2), y + h / 2 - 4, w - 12, theme.quiet);
            return;
        }
        p.chart(chart, x, y, w, h);
        for (int i = 0; i < Chart.COVERS; i++) cover(i, 0, 0, 0, 0);
    }

    public void cover(int index, int x, int y, int w, int h) { chart.cover(index, x * dot, y * dot, w * dot, h * dot); }

    public boolean ahead(Ui ui) {
        if (ui.plain() || !guides.isEmpty()) return false;
        if (theme == null) theme = ui.theme();
        int edge = Kit.MARGIN + 1;
        view.room(room = new View.Room(edge, edge, ui.wide() - 2 * edge, ui.high() - 2 * edge, Kit.STRIP));
        arriving = true;
        tick(ui);
        return true;
    }

    public boolean tick(Ui ui) {
        if (ui.plain()) return false;
        if (!asked) point(null);
        asked = false;
        if (theme == null) return true;
        type = ui.type();
        stale |= dot != ui.dot();
        dot = ui.dot();
        Player me = player();
        boolean told = learn();
        if (arriving && me != null && world.holds(me.x(), me.z())) view.place(me.x(), me.z(), NEAR);
        else if (arriving) view.all();
        arriving = false;
        stale |= (me == null) != (stood == null) || me != null && Math.hypot(me.x() - stood[0], me.z() - stood[1]) > STEP;
        if (stale && !busy) draw(me);
        if (done) adopt();
        view.aim(ui.now(), ui.still(), dot);
        land();
        told |= clock();
        int turn = me == null ? 0 : 1 + Math.floorMod(Math.round((me.yaw() + 180) / 45), 8) + 8 * ((int) me.x() * 0x4000 ^ (int) me.z());
        overlaid &= turn == heading && pins == Pins.all() && (near == null || aside == near.x() > view.x());
        heading = turn;
        if (!overlaid && sketch != null) overlay(me);
        boolean changed = chart.count() != drawn;
        drawn = chart.count();
        return changed || told;
    }

    private boolean learn() {
        Library.Snapshot data = source.get();
        if (data.version() != version) {
            version = data.version();
            Worker.run(() -> fresh = new World(data.catalogue()));
        }
        Owners news = owners;
        boolean told = held != news, larger = fresh != null;
        if (larger) view.bounds(world = fresh);
        if (larger) fresh = null;
        if (larger || told && !held.looksLike(news)) {
            Set<String> all = new LinkedHashSet<>(List.of(Layout.LONGEST));
            for (Land land : world.lands) all.addAll(land.lines());
            for (Guild guild : news.guilds()) all.add(guild.prefix());
            for (Spot spot : world.spots) if (spot.layer() != Layer.GATHERING) all.add(spot.name());
            lessons = List.copyOf(all);
            forgetTexts();
            stale = true;
        }
        held = news;
        stale |= !mine.equals(own);
        mine = own;
        long from = System.nanoTime();
        boolean learning = taught < lessons.size();
        while (taught < lessons.size() && System.nanoTime() - from < PATIENCE) words.learn(type, lessons.get(taught++));
        stale |= learning && taught == lessons.size();
        return told;
    }

    private void draw(Player me) {
        boolean named = taught == lessons.size() && taught > 0;
        if (!named && sketch != null) return;
        busy = true;
        stale = false;
        stood = me == null ? null : new double[] {me.x(), me.z()};
        int picked = chosen instanceof Guild guild ? held.index(guild.id()) : Integer.MIN_VALUE;
        Set<Layer> shown = pointed != null ? Set.of(pointed) : Set.copyOf(layers);
        Sketch.Show show = new Sketch.Show(world, held, held.index(mine), picked, named, pointed, shown, stood, now(), tint, theme, dot, terrain() != null);
        Sketch before = sketch;
        Words words = this.words;
        Worker.run(() -> {
            try {
                next = new Sketch(show, before, spare, words);
            } finally {
                done = true;
            }
        });
    }

    private void adopt() {
        done = busy = false;
        if (next == null) return;
        sketch = next;
        next = null;
        chart.adopt(spare);
        overlaid = false;
    }

    private void land() {
        if (System.nanoTime() - looked > OFTEN) {
            looked = System.nanoTime();
            Pins.refresh();
            if (folder != null && terrain() == null) Worker.run(() -> Terrain.open(folder));
        }
        Terrain land = terrain();
        if (tiles == null && land != null) tiles = new Tiles(land);
        stale |= sketch != null && sketch.show.pictured() != (land != null);
        if (land == null) {
            for (int i = 0; tiles != null && i < Chart.TILES; i++) chart.hide(i);
            tiles = null;
        }
        if (tiles != null) tiles.show(chart, view, room.left() * dot, room.top() * dot, (room.left() + room.wide()) * dot, (room.top() + room.tall()) * dot);
    }

    private boolean clock() {
        long now = now();
        if (sketch == null || now == second) return false;
        second = now;
        stale |= now >= sketch.until;
        if (!sketch.ticks()) return false;
        overlaid = false;
        return safe(hovered) || safe(chosen);
    }

    private boolean safe(Object what) { return what instanceof Land land && held.of(land.name()).safe(second - 1) > 0; }

    private void overlay(Player me) {
        overlaid = true;
        near = null;
        pins = Pins.all();
        chart.rewind();
        chart.always();
        if (hovered instanceof Land land) outline(land, alpha(Theme.WHITE, .9), .1);
        if (chosen instanceof Land land) {
            List<Land> way = world.route(land, held);
            for (int i = 1; i < way.size(); i++) {
                outline(way.get(i), theme.b, .1);
                chart.trail(way.get(i - 1).x(), way.get(i - 1).z(), way.get(i).x(), way.get(i).z(), Theme.WHITE);
            }
            outline(land, theme.b, .2);
        }
        for (Guide spot : guides) reach(spot);
        for (Guide spot : guides) {
            if (guides.size() > FEW) chart.box(spot.x(), spot.z(), -3 * dot, -3 * dot, 7 * dot, 7 * dot).fill(theme.b).ring(Theme.WHITE, Theme.WHITE);
            else pin(spot.x(), spot.z());
        }
        for (Pins.Pin pin : pins) pin(pin.x(), pin.z());
        if (chosen instanceof Spot spot) pin(spot.x(), spot.z());
        sketch.clocks(chart, type, second);
        if (me == null) return;
        int x = (int) Math.floor(me.x()), z = (int) Math.floor(me.z());
        if (pointed != null) nearest(x, z);
        Thing arrow = Thing.arrow((heading - 1) % 8);
        Sketch.thing(chart, x, z, arrow, 0, 0, dot, theme);
        if (!theme.contrast) chart.thing(x, z, arrow, -arrow.wide / 2 * dot, -arrow.tall / 2 * dot, dot, theme.a, false);
    }

    private void nearest(int x, int z) {
        near = world.nearest(pointed, x, z);
        if (near == null) return;
        String[] says = {near.name(), Math.round(Math.hypot(near.x() - x, near.z() - z)) + " blocks"};
        int[] colors = {Theme.WHITE, theme.icon(pointed.thing.mark.hue)};
        aside = near.x() > view.x();
        chart.trail(x, z, near.x(), near.z(), Theme.WHITE);
        int wide = Math.max(type.width(says[0], false), type.width(says[1], false));
        chart.extent((aside ? -8 - wide : 9) * dot, -10 * dot, (aside ? -8 : 9 + wide) * dot, 11 * dot);
        chart.roam(FAR, FAR, FAR, FAR);
        for (int i = 0; i < 2; i++) {
            int from = aside ? -8 - type.width(says[i], false) : 9;
            chart.text(type, says[i], near.x(), near.z(), from * dot, (i * 11 - 9) * dot, dot, colors[i]);
        }
        chart.always();
    }

    private void outline(Land land, int color, double fill) {
        chart.area(land.x0(), land.z0(), land.x1() - land.x0(), land.z1() - land.z0()).fill(alpha(color, fill)).ring(color, color);
    }

    private void reach(Guide spot) {
        int step = Math.max(1, spot.reach() / ROUND);
        for (int down = -spot.reach(); down < spot.reach(); down += step) {
            double middle = down + step / 2.0;
            int half = (int) Math.round(Math.sqrt(Math.max(0, spot.reach() * spot.reach() - middle * middle)));
            if (half > 0) chart.area(spot.x() - half, spot.z() + down, 2 * half, step).fill(alpha(theme.b, .45));
        }
    }

    private void pin(int x, int z) { Sketch.thing(chart, x, z, Thing.PIN, 0, -5, dot, theme); }

    public int count(Layer layer) {
        double left = view.worldX(0), right = view.worldX(room.wide()), top = view.worldZ(room.above()), bottom = view.worldZ(room.tall());
        if (layer == Layer.GUILDS) return (int) world.lands.stream().filter(land -> land.x1() >= left && land.x0() <= right && land.z1() >= top && land.z0() <= bottom).count();
        return (int) world.spots.stream().filter(spot -> spot.layer() == layer && spot.x() >= left && spot.x() <= right && spot.z() >= top && spot.z() <= bottom).count();
    }

    public Object under(double x, double y) {
        if (sketch == null) return null;
        double scale = view.scale(), worldX = view.worldX(x), worldZ = view.worldZ(y);
        for (Pins.Pin pin : pins) if (Math.abs((pin.x() - worldX) * scale) < 6 && Math.abs((pin.z() - worldZ) * scale - 5) < 8) return pin;
        List<Layout.Mark> marks = sketch.layout.marks.get(Layout.band(view.far()));
        Layout.Mark best = null;
        int most = Layout.PEEKING + 1;
        for (int i = 0; i < marks.size() && most > 0; i++) {
            Layout.Mark mark = marks.get(i);
            double right = (worldX - mark.x()) * scale, down = (worldZ - mark.z()) * scale;
            if (right <= -8 || right >= 8 + Sketch.BESIDE * Layout.PEEKING || Math.abs(down) >= 12) continue;
            for (int rear = 0; rear < most && rear <= mark.behind().size(); rear++) {
                if (Math.abs(right - Sketch.BESIDE * rear) >= 8 || Math.abs(down + 2 * rear) >= 8) continue;
                best = mark;
                most = rear;
            }
        }
        if (best != null) return best.count() > 1 ? best : best.spot();
        return shows(Layer.GUILDS) ? world.land(worldX, worldZ) : null;
    }
}
