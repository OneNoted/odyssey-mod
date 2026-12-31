package odyssey.map;

import static odyssey.ui.Color.alpha;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import odyssey.map.Layout.Kind;
import odyssey.map.Layout.Row;
import odyssey.map.World.Land;
import odyssey.map.World.Layer;
import odyssey.map.World.Spot;
import odyssey.ui.Chart;
import odyssey.ui.Theme;
import odyssey.ui.Thing;
import odyssey.ui.Type;

final class Sketch {
    record Show(World world, Owners owners, int mine, int picked, boolean named, Layer only, Set<Layer> layers, double[] me, long now,
        WorldMap.Tint tint, Theme theme, int dot, boolean pictured) {}
    private record Clock(Layout.Piece piece, Land land, int down) {}

    static final int BESIDE = 5;
    private static final int AROUND = 110, FAINT = 0xFF8894A7, SHADOW = 0x990A0A18;
    private static final double CLOSE = -1.5;
    final Show show;
    final Areas areas;
    final Layout layout;
    final long until;
    private final World world;
    private final Owners owners;
    private final Theme theme;
    private final int dot;
    private final int[] colors;
    private final List<Clock> clocks = new ArrayList<>();

    Sketch(Show show, Sketch before, Chart out, Words words) {
        this.show = show;
        world = show.world;
        owners = show.owners;
        theme = show.theme;
        dot = show.dot;
        colors = owners.guilds().stream().mapToInt(Owners.Guild::shown).toArray();
        until = owners.next(show.now);
        areas = before != null && before.world == world && before.owners == owners ? before.areas : new Areas(world, owners);
        layout = new Layout(show, areas, text -> words.width(text, false));
        out.clear();
        out.pair(words.pair());
        out.always();
        if (!show.pictured) ground(out);
        if (show.layers.contains(Layer.GUILDS)) territories(out);
        for (Layout.Piece piece : layout.pieces) {
            out.between(Layout.low(piece.from), Layout.high(piece.to));
            if (piece.at.rows().isEmpty()) mark(out, piece);
            else label(out, words, piece);
        }
        out.always();
    }

    boolean ticks() { return !clocks.isEmpty(); }

    private void ground(Chart out) {
        int all = Math.min(world.lands.size(), Chart.GROUND / 2);
        for (int i = 0; i < all * 2; i++) {
            Land land = world.lands.get(i % all);
            out.ground(i, land.x0() - AROUND, land.z0() - AROUND, land.x1() - land.x0() + 2 * AROUND, land.z1() - land.z0() + 2 * AROUND,
                i < all ? theme.line : theme.dusk, i >= all);
        }
    }

    private void territories(Chart out) {
        for (World.Trail trail : world.trails) out.trail(trail.x0(), trail.z0(), trail.x1(), trail.z1(), alpha(theme.b, .6));
        for (Areas.Box box : areas.fills) {
            int guild = owners.guild(box.land().name());
            double strong = guild == show.mine || guild == show.picked ? .72 : show.picked >= 0 ? .3 : .58;
            out.area(box.x(), box.z(), box.wide(), box.tall()).fill(alpha(tint(box.land()), strong)).fades(-3.4, -.4);
        }
        out.between(-3.4, 31);
        for (Areas.Line line : areas.seams) stroke(out, line, 1, line.guild() < 0 ? alpha(Theme.WHITE, .4) : alpha(colors[line.guild()], .45));
        for (double[] zoom : new double[][] {{-31, CLOSE, 1}, {CLOSE, 31, 2}}) for (int over = 0; over < 2; over++) {
            out.between(zoom[0], zoom[1]);
            for (Areas.Line line : areas.edges) {
                int dots = (int) zoom[2] + (line.guild() == show.mine ? 1 : 0);
                stroke(out, line, dots + 1 - over, over == 0 ? SHADOW : line.guild() == show.picked ? Theme.WHITE : colors[line.guild()]);
            }
        }
        out.always();
    }

    private int tint(Land land) {
        Owners.Hold hold = owners.of(land.name());
        int level = show.tint == WorldMap.Tint.TREASURY ? hold.treasury() : hold.defences();
        return switch (show.tint) {
            case GUILD -> colors[hold.guild()];
            case RESOURCES -> Owners.resource(hold) == 0 ? FAINT : Owners.resource(hold);
            default -> level < 0 ? FAINT : Owners.HEAT[level];
        };
    }

    private void stroke(Chart out, Areas.Line line, int dots, int color) {
        int thick = dots * dot, right = line.right() * thick, down = line.down() * thick;
        boolean flat = line.tall() == 0;
        out.area(line.x(), line.z(), line.wide(), line.tall()).fill(color).grow(right, down, flat ? 0 : right + thick, flat ? down + thick : 0);
    }

    private void mark(Chart out, Layout.Piece piece) {
        out.extent(-8 * dot, -8 * dot, (8 + BESIDE * piece.at.behind().size()) * dot, 8 * dot);
        out.roam(0, 0, 0, 0);
        for (int at = piece.at.behind().size(); at > 0; at--) thing(out, piece.at.x(), piece.at.z(), piece.at.behind().get(at - 1), BESIDE * at, -2 * at, dot, theme);
        thing(out, piece.at.x(), piece.at.z(), world.thing((Spot) piece.at.owner()), 0, 0, dot, theme);
    }

    private void frame(Chart out, Layout.Piece piece) {
        int half = piece.wide / 2 + 1;
        out.between(Layout.low(piece.from), Layout.high(piece.to));
        out.extent(-half * dot, (piece.at.down() - 1) * dot, half * dot, (piece.at.down() + piece.tall) * dot);
        if (piece.at.owner() instanceof Land) out.roam(piece.room[0] * dot, piece.room[1] * dot, piece.room[2] * dot, piece.room[3] * dot);
        else out.roam(0, 0, 0, 0);
    }

    private void label(Chart out, Words words, Layout.Piece piece) {
        frame(out, piece);
        int down = piece.at.down();
        for (Row row : piece.at.rows()) {
            int left = -(row.kind() == Kind.THINGS ? row.things().size() * Layout.THING : words.width(row.text(), false) - 1) / 2;
            if (row.kind() == Kind.CLOCK) clocks.add(new Clock(piece, (Land) piece.at.owner(), down));
            else if (row.kind() != Kind.THINGS) out.text(words, row.text(), piece.at.x(), piece.at.z(), left * dot, (down + 1) * dot, dot, color(piece, row.kind()));
            for (int i = 0; i < row.things().size(); i++) {
                thing(out, piece.at.x(), piece.at.z(), row.things().get(i), left + i * Layout.THING + Layout.THING / 2, down + Layout.THING / 2, dot, theme);
            }
            down += row.tall();
        }
    }

    private int color(Layout.Piece piece, Kind kind) {
        if (piece.at.owner() instanceof Spot) return theme.soft;
        if (piece.at.owner() instanceof Owners.Guild guild) return guild.written();
        return kind == Kind.NAME ? Theme.WHITE : owners.owner(((Land) piece.at.owner()).name()).written();
    }

    void clocks(Chart out, Type type, long now) {
        for (Clock clock : clocks) {
            String left = Owners.time(owners.of(clock.land.name()).safe(now));
            frame(out, clock.piece);
            out.text(type, left, clock.piece.at.x(), clock.piece.at.z(), -type.width(left, false) / 2 * dot, (clock.down + 1) * dot, dot, theme.b);
        }
        out.always();
    }

    static void thing(Chart out, int x, int z, Thing thing, int right, int down, int dot, Theme t) {
        if (!t.contrast) {
            out.thing(x, z, thing, (right - thing.wide / 2) * dot, (down - thing.tall / 2) * dot, dot, Theme.WHITE);
            return;
        }
        out.box(x, z, (right - 6) * dot, (down - 6) * dot, 13 * dot, 13 * dot).fill(t.ink).ring(Theme.WHITE, Theme.WHITE);
        out.icon(x, z, thing.mark, (right - 4) * dot, (down - 4) * dot, dot, t.icon(thing.mark.hue));
    }
}
