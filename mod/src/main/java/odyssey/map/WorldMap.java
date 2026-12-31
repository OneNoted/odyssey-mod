package odyssey.map;

import static odyssey.ui.Color.alpha;
import static odyssey.ui.Color.mix;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import odyssey.lookup.Library;
import odyssey.map.World.Land;
import odyssey.map.World.Layer;
import odyssey.map.World.Spot;
import odyssey.settings.Settings;
import odyssey.ui.Chart;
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

    private record Drawn(Layout layout) {}

    private static final long PATIENCE = 200_000, OFTEN = 2_000_000_000L;
    private static final int AROUND = 110, BESIDE = 5, STEP = 8;
    private static final double NEAR = -1.125;
    long looked;
    private double wholeX, wholeZ, wholeFar;
    private boolean arriving, whole;
    private static Supplier<int[]> palette = () -> new int[256];
    private static Path file, folder;
    private static boolean opening;
    private static volatile Painted painted;
    private static volatile WorldMap only;
    private static boolean listening;
    private static Player player;
    public final View view = new View();
    public final Chart chart = new Chart(view);
    private final Chart spare = new Chart(view);
    private final Set<Layer> layers = EnumSet.complementOf(EnumSet.of(Layer.GATHERING));
    private Layer pointed;
    private boolean asked;
    boolean aside;
    Spot near;
    int nearWide;
    private final int[] plates = new int[Chart.COVERS * 4];
    private double[] stood;
    private Type type;
    private final List<Spot> guides = new ArrayList<>();
    private final Words words = new Words();
    private List<String> lessons = List.of();
    private volatile World fresh;
    private volatile Drawn ready;
    private World world = new World(null);
    private static volatile Owners owners = Owners.NONE;
    private static volatile String own = "";
    private Owners held = Owners.NONE;
    private String mine = "";
    private volatile Areas areas;
    private Layout layout;
    private Tiles tiles;
    private Theme theme;
    private Object hovered, chosen;
    private int version = -1, taught, dot, drawn, arrow;
    int left, top, wide, tall;
    private boolean lands = true, stale = true, busy, placed, overlaid, relearn, pictured, shown;

    private final Supplier<Library.Snapshot> source;

    WorldMap(Supplier<Library.Snapshot> source) { this.source = source; }

    public static WorldMap get() {
        if (only == null) {
            only = new WorldMap(Library::snapshot);
            if (!listening) Pins.listen(() -> {
                WorldMap map = only;
                if (map != null) map.overlaid = false;
            });
            listening = true;
        }
        return only;
    }

    public static Player player() { return player != null && player.here() ? player : null; }
    public static WorldMap known() { return only; }

    public static void start(Path land, Path pictures, Path pins, Supplier<int[]> colors, Player who, Consumer<String> problems) {
        file = land;
        folder = pictures;
        palette = colors;
        player = who;
        Worker.problems = problems;
        Pins.start(pins, problems);
    }

    public static void begin(Painted land, Player who) {
        painted = land;
        player = who;
        own = "";
        only = null;
    }

    public static Painted painted() {
        if (painted != null || file == null) return painted;
        try {
            return painted = new Painted(file, palette.get());
        } catch (IOException | RuntimeException broken) {
            Worker.problems.accept("The painted map is not available: " + broken.getMessage());
            file = null;
            return null;
        }
    }

    static void lost(InternalError full) {
        painted = null;
        file = null;
        Worker.problems.accept("The painted map can't be saved, so painting stops until the next start: " + full.getMessage());
    }

    public static boolean wantsLand(boolean there) { return there && Settings.MAP.get() && Settings.MAP_LAND.get(); }
    private static Terrain terrain() { return Settings.MAP_LAND.get() ? Terrain.now() : null; }
    public static boolean paints() { return painted != null; }
    public World world() { return world; }
    public boolean lands() { return lands; }
    public boolean shows(Layer layer) { return layers.contains(layer); }
    public Object chosen() { return chosen; }
    public Tiles tiles() { return tiles; }
    public boolean drawn() { return !busy && !stale && taught == lessons.size() && version >= 0 && layout != null; }
    public boolean settled() { return drawn() && (tiles == null || tiles.settled()); }

    public void lands(boolean on) {
        lands = on;
        stale = true;
    }

    public void show(Layer layer, boolean on) {
        if (on) layers.add(layer);
        else layers.remove(layer);
        stale = true;
    }

    public void choose(Object what) {
        chosen = what;
        overlaid = false;
    }

    public void guide(List<Spot> spots) {
        if (guides.equals(spots)) return;
        guides.clear();
        guides.addAll(spots);
        overlaid = false;
        if (spots.isEmpty()) return;
        int x0 = Integer.MAX_VALUE, z0 = x0, x1 = Integer.MIN_VALUE, z1 = x1;
        for (Spot spot : spots) {
            x0 = Math.min(x0, spot.x());
            x1 = Math.max(x1, spot.x());
            z0 = Math.min(z0, spot.z());
            z1 = Math.max(z1, spot.z());
        }
        double far = Math.log(Math.min(wide / Math.max(900.0, (x1 - x0) * 1.3), tall / Math.max(450.0, (z1 - z0) * 1.4))) / Math.log(2);
        view.place((x0 + x1) / 2.0, (z0 + z1) / 2.0, far);
        placed = true;
    }

    void arrive() { arriving = true; }

    private void all() {
        placed = whole = true;
        view.all();
        wholeX = view.x();
        wholeZ = view.z();
        wholeFar = view.far();
    }

    public void rest() {
        if (tiles != null) tiles.forget();
        chart.touch();
    }

    public void paint(Paint p, int x, int y, int w, int h, int cut) {
        if (theme == null || theme.a != p.theme.a || theme.b != p.theme.b || theme.contrast != p.theme.contrast) stale = true;
        theme = p.theme;
        int[] at = p.place(x, y);
        left = at[0];
        top = at[1];
        wide = w;
        tall = h;
        view.room(left, top, w, h);
        p.box(x, y, w, h).cut(cut).fill(mix(theme.ink, 0xFF000000, .35), theme.ink);
        if (p.plain()) {
            String text = "The map is not available";
            p.text(text, x + Math.max(6, (w - p.width(text)) / 2), y + h / 2 - 4, w - 12, theme.quiet);
            return;
        }
        p.chart(chart, x, y, w, h, cut);
        for (int i = 0; i < Chart.COVERS; i++) cover(i, 0, 0, 0, 0);
    }

    public void cover(int index, int x, int y, int w, int h) {
        chart.cover(index, x * dot, y * dot, w * dot, h * dot);
        plates[index * 4] = x;
        plates[index * 4 + 1] = y;
        plates[index * 4 + 2] = x + w;
        plates[index * 4 + 3] = y + h;
    }

    public boolean ahead(Ui ui) {
        if (ui.plain() || !guides.isEmpty()) return false;
        if (theme == null) theme = ui.theme();
        left = (ui.wide() - ui.pageWide()) / 2 + 1;
        top = (ui.high() - ui.pageHigh()) / 2 + 2;
        wide = ui.pageWide() - 2;
        tall = ui.pageHigh() - 3;
        view.room(left, top, wide, tall);
        arriving = true;
        tick(ui);
        return true;
    }

    public boolean tick(Ui ui) {
        if (ui.plain()) return false;
        if (!asked) point(null);
        asked = false;
        if (theme == null) return true;
        if (dot != ui.dot()) {
            dot = ui.dot();
            stale = true;
        }
        Library.Snapshot data = source.get();
        if (data.version() != version) {
            version = data.version();
            Worker.run(() -> fresh = new World(data.catalogue()));
        }
        World next = fresh;
        if (next != null) {
            fresh = null;
            world = next;
            view.bounds(next.minX, next.minZ, next.maxX, next.maxZ);
            if (!placed || whole && view.x() == wholeX && view.z() == wholeZ && view.far() == wholeFar) all();
            lessons = lessons();
            taught = 0;
            stale = true;
        }
        Owners news = owners;
        boolean told = held != news;
        if (told) {
            held = news;
            lessons = lessons();
            taught = 0;
        }
        if (!mine.equals(own)) {
            mine = own;
            stale = true;
        }
        if (relearn && !busy) {
            relearn = false;
            words.clear();
            taught = 0;
        }
        if (arriving) {
            arriving = false;
            Player me = player();
            if (me != null && world.holds(me.x(), me.z())) {
                whole = false;
                placed = true;
                view.place(me.x(), me.z(), NEAR);
            } else all();
        }
        type = ui.type();
        learn(type);
        Player now = player();
        if ((now == null) != (stood == null) || now != null && Math.hypot(now.x() - stood[0], now.z() - stood[1]) > STEP) stale = true;
        if (stale && !busy) draw(ui.type());
        Drawn done = ready;
        if (done != null) {
            ready = null;
            busy = false;
            layout = done.layout;
            chart.adopt(spare);
            overlaid = false;
        }
        view.aim(ui.now(), ui.still(), dot);
        Painted land = painted;
        if (!opening) {
            opening = true;
            Worker.run(() -> {
                if (file != null && Files.exists(file)) painted();
            });
            if (folder != null) Worker.run(() -> Terrain.open(folder, false));
        }
        Terrain real = terrain();
        if (tiles == null && (land != null || real != null)) tiles = new Tiles(new Ground(WorldMap::terrain, () -> painted));
        if (pictured != (real != null && real.whole())) {
            pictured = !pictured;
            stale = true;
        }
        if (shown != (real != null)) {
            shown = !shown;
            if (tiles != null && !shown) tiles.forget();
        }
        if (tiles != null && System.nanoTime() - looked > OFTEN) {
            looked = System.nanoTime();
            if (land != null) Worker.run(land::refresh);
            Pins.refresh();
        }
        if (tiles != null) tiles.show(chart, view, left * dot, top * dot, (left + wide) * dot, (top + tall) * dot);
        int heading = heading();
        if (heading != arrow) {
            arrow = heading;
            overlaid = false;
        }
        if (near != null && aside != leftward()) overlaid = false;
        if (!overlaid) overlay();
        boolean changed = chart.count() != drawn;
        drawn = chart.count();
        return changed || told;
    }

    public void forgetTexts() { relearn = true; }

    private List<String> lessons() {
        Set<String> all = new LinkedHashSet<>();
        for (int i = 2; i < 100; i++) all.add(Integer.toString(i));
        all.add("99+");
        for (Land land : world.lands) all.add(land.name());
        for (Owners.Guild guild : owners.guilds()) all.add(guild.prefix());
        for (Spot spot : world.spots) if (spot.layer() != Layer.GATHERING) all.add(spot.name());
        return List.copyOf(all);
    }

    private void learn(Type type) {
        if (taught == lessons.size() || busy) return;
        long from = System.nanoTime();
        while (taught < lessons.size() && System.nanoTime() - from < PATIENCE) {
            String text = lessons.get(taught++);
            if (!words.knows(text)) words.learn(type, text);
        }
        if (taught == lessons.size()) stale = true;
    }

    private void draw(Type type) {
        boolean named = taught == lessons.size() && taught > 0;
        if (!named && layout != null && layout.lands == lands) return;
        busy = true;
        stale = false;
        World world = this.world;
        Layer only = pointed;
        Set<Layer> shown = only != null ? EnumSet.of(only) : layers.isEmpty() ? EnumSet.noneOf(Layer.class) : EnumSet.copyOf(layers);
        boolean lands = this.lands;
        int dot = this.dot;
        Theme t = theme;
        Owners held = this.held;
        String mine = this.mine;
        Player who = player();
        double[] me = stood = who == null ? null : new double[] {who.x(), who.z()};
        Worker.run(() -> {
            Layout next = layout;
            try {
                Areas here = areas;
                if (here == null || here.world != world || here.owners != held) areas = here = new Areas(world, held);
                next = new Layout(world, here.labels, me, lands, named, only, shown, text -> words.width(text, false));
                write(spare, world, here, next, held.index(mine), dot, t);
            } finally {
                ready = new Drawn(next);
            }
        });
    }

    private void write(Chart out, World world, Areas areas, Layout layout, int mine, int dot, Theme t) {
        out.clear();
        out.pair(words.pair());
        out.always();
        int coast = mix(t.ink, t.trim, .75), ground = mix(t.deep, t.panel, .55), all = Math.min(world.lands.size(), Chart.GROUND / 2);
        for (int i = 0; i < all * 2 && !pictured; i++) {
            Land land = world.lands.get(i % all);
            out.ground(i, land.x0() - AROUND, land.z0() - AROUND, land.x1() - land.x0() + 2 * AROUND, land.z1() - land.z0() + 2 * AROUND, i < all ? coast : ground, i >= all);
        }
        if (layout.lands) {
            for (World.Trail trail : world.trails) out.trail(trail.x0(), trail.z0(), trail.x1(), trail.z1(), alpha(t.b, .6));
            for (Areas.Box box : areas.fills) out.area(box.x(), box.z(), box.wide(), box.tall()).fill(alpha(color(areas.owners, box.guild(), t), box.guild() == mine ? .6 : .4)).fades(-3.2, -.4);
            out.between(-3.4, -.6);
            for (Areas.Line line : areas.seams) stroke(out, line, dot, alpha(Theme.WHITE, line.guild() < 0 ? .4 : .2));
            out.always();
            for (Areas.Line line : areas.edges) stroke(out, line, (line.guild() == mine ? 3 : 2) * dot, alpha(0xFF0A0A0C, .6));
            for (Areas.Line line : areas.edges) stroke(out, line, (line.guild() == mine ? 2 : 1) * dot, color(areas.owners, line.guild(), t));
        }
        for (int i = 0; i < layout.pieces.size(); i++) {
            Layout.Piece piece = layout.pieces.get(i);
            out.between(Layout.low(piece.from()), Layout.high(layout.ends[i]));
            boolean spot = piece.owner() instanceof Spot, count = spot && piece.down() == 0;
            int half = words.knows(piece.text()) ? words.width(piece.text(), false) * piece.size() / 2 : 0;
            if (count) out.extent(-8 * dot, -8 * dot, (8 + BESIDE * piece.behind().size()) * dot, 8 * dot);
            else out.extent(-half * dot, piece.down() * dot, half * dot, (piece.down() + 9 * piece.size()) * dot);
            if (count) {
                for (int at = piece.behind().size(); at > 0; at--) thing(out, piece.x(), piece.z(), piece.behind().get(at - 1), BESIDE * at, -2 * at, dot, t);
                thing(out, piece.x(), piece.z(), world.thing((Spot) piece.owner()), 0, 0, dot, t);
            } else if (piece.owner() instanceof Areas.Label tag) out.text(words, piece.text(), piece.x(), piece.z(), -(words.width(piece.text(), false) - 1) * piece.size() * dot / 2, piece.down() * dot, piece.size() * dot, Theme.WHITE);
            else out.text(words, piece.text(), piece.x(), piece.z(), -(words.width(piece.text(), false) - 1) * dot / 2, piece.down() * dot, dot, spot ? t.soft : Theme.WHITE);
        }
        out.always();
    }

    private static int color(Owners held, int guild, Theme t) { return guild < 0 ? t.soft : Theme.readable(0xFF000000 | held.guilds().get(guild).color(), 0xFF0A0A18); }

    private static void stroke(Chart out, Areas.Line line, int thick, int color) {
        boolean across = line.tall() == 0, before = line.right() < 0 || line.down() < 0;
        int from = before ? -thick : 0, to = before ? 0 : thick;
        out.area(line.x(), line.z(), line.wide(), line.tall()).fill(color).grow(across ? 0 : from, across ? from : 0, across ? 0 : to, across ? to : 0);
    }

    public static void owned(Owners now) { owners = now; }
    public static void own(String guild) { own = guild == null ? "" : guild; }

    private int heading() {
        if (player() == null) return 0;
        int turn = Math.floorMod(Math.round((player.yaw() + 180) / 45), 8);
        return 1 + turn + 8 * (((int) Math.floor(player.x()) & 0x3FFF) * 0x4000 + ((int) Math.floor(player.z()) & 0x3FFF));
    }

    private void overlay() {
        overlaid = true;
        near = null;
        chart.rewind();
        chart.always();
        if (hovered instanceof Land land) outline(land, alpha(Theme.WHITE, .9), alpha(Theme.WHITE, .9), alpha(theme.b, .12));
        else chart.area(0, 0, 0, 0);
        if (chosen instanceof Land land) outline(land, theme.a, theme.b, alpha(theme.b, .16));
        for (int i = 0; i < Math.min(guides.size(), 160); i++) {
            Spot spot = guides.get(i);
            if (guides.size() > 8) chart.box(spot.x(), spot.z(), -dot, -dot, 3 * dot, 3 * dot).fill(theme.b).ring(theme.ink, theme.ink);
            else pin(spot.x(), spot.z());
        }
        for (Pins.Pin pin : Pins.all()) pin(pin.x(), pin.z());
        if (chosen instanceof Spot spot) pin(spot.x(), spot.z());
        if (arrow == 0) return;
        if (pointed != null) nearest();
        Thing me = Thing.arrow(arrow - 1);
        int x = (int) Math.floor(player.x()), z = (int) Math.floor(player.z());
        thing(chart, x, z, me, 0, 0, dot, theme);
        if (!theme.contrast) chart.thing(x, z, me, -me.wide / 2 * dot, -me.tall / 2 * dot, dot, theme.a, false);
    }

    private void nearest() {
        double x = player.x(), z = player.z();
        near = world.nearest(pointed, x, z);
        if (near == null) return;
        String[] says = {near.name(), Math.round(Math.hypot(near.x() - x, near.z() - z)) + " blocks"};
        for (String text : says) if (!words.knows(text)) {
            if (busy) {
                near = null;
                return;
            }
            words.learn(type, text);
        }
        nearWide = Math.max(words.width(says[0], false), words.width(says[1], false));
        aside = leftward();
        chart.trail((int) x, (int) z, near.x(), near.z(), Theme.WHITE);
        chart.text(words, says[0], near.x(), near.z(), (aside ? -8 - words.width(says[0], false) : 9) * dot, -9 * dot, dot, Theme.WHITE);
        chart.text(words, says[1], near.x(), near.z(), (aside ? -8 - words.width(says[1], false) : 9) * dot, 2 * dot, dot, theme.icon(pointed.thing.mark.hue));
    }

    private boolean leftward() {
        double x = left + (near.x() - view.worldX(0)) * view.scale(), y = top + (near.z() - view.worldZ(0)) * view.scale();
        return !free(x + 9, y, x + 9 + nearWide) && free(x - 9 - nearWide, y, x - 9);
    }

    boolean free(double from, double y, double to) {
        if (from < left || to > left + wide) return false;
        for (int i = 0; i < plates.length; i += 4) if (from < plates[i + 2] && to > plates[i] && y - 10 < plates[i + 3] && y + 11 > plates[i + 1]) return false;
        return true;
    }

    public Layer pointed() { return pointed; }

    public void point(Layer at) {
        asked = at != null;
        if (at == pointed) return;
        pointed = at;
        stale = true;
        overlaid = false;
    }

    public static void forget() {
        Worker.run(() -> {
            Painted land = painted();
            if (land != null) land.forget();
        });
    }

    public int count(Layer layer) {
        double left = view.worldX(0), right = view.worldX(wide), top = view.worldZ(0), bottom = view.worldZ(tall);
        int sum = 0;
        if (layer == null) for (Land land : world.lands) sum += land.x() >= left && land.x() <= right && land.z() >= top && land.z() <= bottom ? 1 : 0;
        else for (Spot spot : world.spots) sum += spot.layer() == layer && spot.x() >= left && spot.x() <= right && spot.z() >= top && spot.z() <= bottom ? 1 : 0;
        return sum;
    }

    private void outline(Land land, int from, int to, int fill) { chart.area(land.x0(), land.z0(), land.x1() - land.x0(), land.z1() - land.z0()).fill(fill).ring(from, to); }

    private void pin(int x, int z) { thing(chart, x, z, Thing.PIN, 0, -5, dot, theme); }

    private static void thing(Chart out, int x, int z, Thing thing, int right, int down, int dot, Theme t) {
        if (!t.contrast) {
            out.thing(x, z, thing, (right - thing.wide / 2) * dot, (down - thing.tall / 2) * dot, dot, Theme.WHITE);
            return;
        }
        out.box(x, z, (right - 6) * dot, (down - 6) * dot, 13 * dot, 13 * dot).cut(3).fill(t.ink).ring(Theme.WHITE, Theme.WHITE);
        out.icon(x, z, thing.mark, (right - 4) * dot, (down - 4) * dot, dot, t.icon(thing.mark.hue));
    }

    public boolean hover(Object what) {
        if (what == hovered) return false;
        hovered = what;
        overlaid = false;
        return true;
    }

    public Object hovered() { return hovered; }
    public Owners owners() { return held; }
    Areas areas() { return areas; }
    List<Layout.Mark> marks(double far) { return layout.marks.get(Layout.band(far)); }

    public Object under(double x, double y) {
        if (layout == null) return null;
        double scale = view.scale(), worldX = view.worldX(x), worldZ = view.worldZ(y);
        for (Pins.Pin pin : Pins.all()) if (Math.abs((pin.x() - worldX) * scale) < 6 && Math.abs((pin.z() - worldZ) * scale - 5) < 8) return pin;
        List<Layout.Mark> marks = marks(view.far());
        for (int rear = 0; rear <= Layout.PEEKING; rear++) for (int i = 0; i < marks.size(); i++) {
            Layout.Mark mark = marks.get(i);
            if (rear <= mark.behind().size() && Math.abs((worldX - mark.spot().x()) * scale - BESIDE * rear) < 8 && Math.abs((worldZ - mark.spot().z()) * scale + 2 * rear) < 8) return mark.count() > 1 ? mark : mark.spot();
        }
        return lands ? world.land(worldX, worldZ) : null;
    }

    public void closer(Object cluster, double now) { if (cluster instanceof Layout.Mark mark) view.fly(mark.spot().x(), mark.spot().z(), view.far() + 1.5, now); }
}
