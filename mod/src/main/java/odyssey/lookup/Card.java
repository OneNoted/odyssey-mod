package odyssey.lookup;

import static odyssey.ui.Color.alpha;
import static odyssey.ui.Color.mix;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import odyssey.hud.Goals;
import odyssey.lookup.Catalogue.Details;
import odyssey.lookup.Catalogue.Kind;
import odyssey.lookup.Catalogue.Source;
import odyssey.lookup.Catalogue.Stat;
import odyssey.lookup.Catalogue.Tier;
import odyssey.map.Pins;
import odyssey.map.World;
import odyssey.map.WorldMap;
import odyssey.settings.Settings;
import odyssey.ui.Icon;
import odyssey.ui.Node;
import odyssey.ui.Paint;
import odyssey.ui.Parts;
import odyssey.ui.Theme;
import odyssey.ui.Turn;
import odyssey.ui.Type;
import odyssey.ui.Ui;

public final class Card {
    interface Go { void to(String way, int[] ids); }

    private enum Page { FACTS, MAP, STORY }
    private record Line(String left, int color, String right, int tint) {}

    static final int WIDE = 200, CASE = 66, ROW = 10;
    private static final int[] TIERS = {0xFFAEBEDF, 0xFFFFFFFF, 0xFFFFFF55, 0xFFFF55FF, 0xFF55FF55, 0xFF5CEFFF, 0xFFFF5555, 0xFFB45CFF, 0xFFAEBEDF, 0xFFFFFF55, 0xFFFF55FF, 0xFF5CEFFF};
    private static final List<String> SKILLS = List.of("Strength", "Dexterity", "Intelligence", "Defence", "Agility"), ELEMENTS = List.of("Earth", "Thunder", "Water", "Fire", "Air"), SIGNS = List.of("✤", "✦", "❉", "✹", "❋");
    private static final int[] COLORS = {0xFF5AD15A, 0xFFFFFF55, 0xFF5CEFFF, 0xFFFF6B5E, 0xFFFFFFFF};
    private static final int NEUTRAL = 0xFFFFAA00, GOOD = 0xFF7CF58A, POOR = 0xFFFF7F86;
    private final Ui ui;
    private final Parts parts;
    private final Theme t;
    private final Turn turn;
    private Page page = Page.FACTS;
    private boolean large, mapped;
    private int from;

    public Card(Ui ui, Turn turn) {
        this.ui = ui;
        this.turn = turn;
        parts = new Parts(ui);
        t = ui.theme();
    }

    public static int tint(Catalogue all, int id) { return TIERS[all.tier(id).ordinal()]; }
    static boolean flat(Catalogue all, int id) { return all.icon(id).item().isEmpty() && all.icon(id).skin().isEmpty(); }
    public static Object picture(Catalogue all, int id) {
        return !flat(all, id) ? all.icon(id) : switch (all.kind(id)) {
            case EVENT -> "minecraft:clock";
            case TERRITORY -> "minecraft:blue_banner";
            case RECIPE -> "minecraft:crafting_table";
            default -> "minecraft:filled_map";
        };
    }

    boolean shut() {
        boolean was = large;
        large = false;
        return was;
    }

    void rest() { from = 0; }

    void roll(int lines) { from = Math.max(0, from + lines); }

    Node build(Library.Snapshot data, int id, Go go) {
        Catalogue all = data.catalogue();
        Relations links = data.relations();
        Details d = all.details(id);
        mapped = false;
        int tint = tint(all, id);
        List<Source> spots = spots(all, links, d, id);
        Node model = Node.stack().grow(1).key("view").grip(turn).says(all.name(id), "Model", "", "Drag to turn, scroll to zoom");
        model.paint(p -> p.model(picture(all, id), 0, 0, model.width(), model.height(), turn));
        Node view = Node.stack(model).pad(1, 1).grow(1);
        view.paint(p -> p.box(0, 0, view.width(), view.height()).cut(1).fill(mix(t.ink, 0xFF000000, .3), mix(t.ink, tint, .24)).ring(mix(t.ink, tint, .5)));
        Node size = parts.key(large ? Icon.CLOSE : Icon.CUBE, large ? "Smaller" : "Larger", false, () -> large = !large), card = Node.column().width(WIDE).key("card").gap(5).tall(Integer.MAX_VALUE);
        if (large) return card.with(view, Node.row(Node.space(), size).fill());
        card.with(Node.row(Node.stack(view).size(74, CASE), head(all, d, id, tint).fill(), parts.tower(size, pin(all, d, spots, id))).gap(7).fill());
        List<Line> facts = facts(all, links, d, id), story = story(d, tint);
        List<Page> pages = new ArrayList<>();
        if (!facts.isEmpty()) pages.add(Page.FACTS);
        if (!spots.isEmpty() && Settings.MAP.get()) pages.add(Page.MAP);
        if (!story.isEmpty()) pages.add(Page.STORY);
        Page now = pages.contains(page) ? page : pages.isEmpty() ? null : pages.getFirst();
        card.with(now == null ? Node.space() : now == Page.MAP ? map(id, spots) : lines(now == Page.FACTS ? facts : story));
        List<Node> row = new ArrayList<>();
        if (pages.size() > 1) for (Page one : pages) row.add(parts.key(one == Page.FACTS ? Icon.LINES : one == Page.MAP ? Icon.PIN : Icon.BOOK, one == Page.FACTS ? "Numbers" : one == Page.MAP ? "Map" : "Story and bonuses", one == now, () -> {
            from = 0;
            page = one;
        }));
        Object[][] ways = {{"From", links.from(id)}, {"Uses", links.uses(id)}, {"Set", links.together(id)}, {"Rivals", links.rivals(id)}};
        for (Object[] way : ways) if (((int[]) way[1]).length > 0 && row.size() < 7) row.add(parts.button((String) way[0], null, Parts.Kind.PLAIN, () -> go.to((String) way[0], (int[]) way[1])));
        return card.with(row.isEmpty() ? null : parts.bar(row.toArray(Node[]::new)));
    }

    private Node pin(Catalogue all, Details d, List<Source> spots, int id) {
        String name = all.name(id);
        if (flat(all, id)) {
            if (spots.isEmpty()) return null;
            Source first = spots.getFirst();
            Pins.Pin pin = new Pins.Pin(name, first.x(), first.y(), first.z(), t.b);
            boolean on = Pins.all().contains(pin);
            return parts.key(Icon.COMPASS, "Compass", on, () -> {
                if (on) Pins.remove(pin);
                else Pins.add(pin);
            });
        }
        boolean on = Goals.has(name);
        return parts.key(Icon.TICK, "Shopping list", on, () -> {
            List<Goals.Need> needs = new ArrayList<>();
            for (String need : d.needs()) if (need.contains(" × ")) needs.add(new Goals.Need(need.split(" × ", 2)[1], Integer.parseInt(need.split(" × ", 2)[0])));
            if (needs.isEmpty()) needs.add(new Goals.Need(name, 1));
            Goals.toggle(new Goals.Goal(name, needs));
        });
    }

    private static String kind(Catalogue all, int id) {
        Tier tier = all.tier(id);
        String kind = all.sub(id).isEmpty() ? word(all.kind(id).name()) : all.sub(id), stars = tier.ordinal() > Tier.STAR0.ordinal() ? " " + "✫".repeat(tier.ordinal() - Tier.STAR0.ordinal()) : "";
        return (tier.ordinal() >= Tier.NORMAL.ordinal() && tier.ordinal() <= Tier.MYTHIC.ordinal() ? word(tier.name()) + " " + kind.toLowerCase(Locale.ROOT) : kind) + stars;
    }

    private static List<Source> spots(Catalogue all, Relations links, Details d, int id) {
        List<Source> out = new ArrayList<>(d.sources().stream().filter(s -> s.placed() && !s.type().equals("Corner")).toList());
        if (out.isEmpty()) for (int place : links.from(id)) if (flat(all, place)) out.addAll(all.details(place).sources().stream().filter(s -> s.placed() && !s.type().equals("Corner")).toList());
        return out;
    }

    private Node head(Catalogue all, Details d, int id, int tint) {
        Node head = Node.column(Node.words(all.name(id), tint), Node.text(kind(all, id), t.soft), all.level(id) > 0 ? Node.text("Level " + all.level(id), Theme.TEXT) : null).gap(3);
        List<Node> needs = new ArrayList<>();
        for (int i = 0; i < 5; i++) for (String need : d.needs()) if (need.startsWith(SKILLS.get(i) + " ")) needs.add(Node.text(SIGNS.get(i) + " " + need.substring(SKILLS.get(i).length() + 1), COLORS[i]));
        String speed = "", slots = "";
        for (String note : d.notes()) {
            if (note.startsWith("Attack speed ")) speed = note.substring(13);
            if (note.startsWith("Powder slots ")) slots = note.substring(13) + " slots";
        }
        for (int i = 0; i < needs.size(); i += 3) head.with(Node.row(needs.subList(i, Math.min(i + 3, needs.size())).toArray(Node[]::new)).gap(6));
        if (needs.size() <= 3) for (String more : new String[] {speed, slots}) head.with(more.isEmpty() ? null : Node.text(more, t.quiet));
        return head;
    }

    private static int element(String stat) {
        for (int i = 0; i < 5; i++) if (stat.contains(ELEMENTS.get(i)) || stat.contains(ELEMENTS.get(i).toLowerCase(Locale.ROOT)) || stat.equals(SKILLS.get(i))) return i;
        return -1;
    }

    private List<Line> facts(Catalogue all, Relations links, Details d, int id) {
        List<Line> out = new ArrayList<>();
        for (Stat s : d.base()) {
            int element = element(s.name());
            boolean neutral = s.name().equals("Damage");
            out.add(new Line((element >= 0 ? SIGNS.get(element) + " " : neutral ? "✣ " : "") + (neutral ? "Neutral damage" : s.name()), element >= 0 ? COLORS[element] : neutral ? NEUTRAL : POOR, value(s, false), Theme.TEXT));
        }
        for (Stat s : d.stats()) {
            int element = element(s.name());
            out.add(new Line((element >= 0 ? SIGNS.get(element) + " " : "") + s.name(), element >= 0 ? COLORS[element] : t.soft, value(s, true), s.good() ? GOOD : POOR));
        }
        for (String need : d.needs()) if (need.contains(" × ")) out.add(new Line(need.split(" × ", 2)[1], t.soft, need.split(" × ", 2)[0], NEUTRAL));
        for (String note : d.notes()) if (note.matches("(Gathering speed|Durability|Average dps) .*")) out.add(new Line(note.substring(0, note.lastIndexOf(' ')), t.soft, note.substring(note.lastIndexOf(' ') + 1), Theme.TEXT));
        d.sources().stream().filter(s -> !s.type().equals("Corner") && !s.type().equals("Material") && !s.name().equals(all.name(id)))
            .map(s -> new Line("From " + s.name(), t.quiet, s.type().equals("Mob") ? "" : s.type(), t.quiet)).distinct().limit(3).forEach(out::add);
        return out;
    }

    private List<Line> story(Details d, int tint) {
        List<Line> out = new ArrayList<>();
        for (String major : d.majors()) {
            String[] parts = major.split(" · ", 2);
            out.add(new Line(parts[0], tint, "", 0));
            if (parts.length > 1) add(out, parts[1], t.soft);
        }
        for (String need : d.needs()) if (need.startsWith("Quest ")) add(out, "Needs the quest " + need.substring(6), t.soft);
        for (String note : d.notes()) if (!note.matches("(Attack speed|Powder slots|Average dps|Gathering speed|Durability) .*")) add(out, note, t.soft);
        if (!d.lore().isEmpty()) add(out, d.lore().replaceAll("\\s+", " "), t.quiet);
        return out;
    }

    private void add(List<Line> out, String text, int color) {
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (!line.isEmpty() && ui.type().width(line + " " + word, false) > WIDE - 8) {
                out.add(new Line(line.toString(), color, "", 0));
                line.setLength(0);
            }
            line.append(line.isEmpty() ? "" : " ").append(word);
        }
        out.add(new Line(line.toString(), color, "", 0));
    }

    private Node lines(List<Line> lines) {
        Node list = Node.stack().grow(1).key("lines").roll(way -> from -= way * 2);
        return list.paint(p -> {
            int room = list.height(), most = room / ROW;
            from = Math.clamp(from, 0, Math.max(0, lines.size() - most));
            for (int i = from; i < Math.min(lines.size(), from + most); i++) {
                Line line = lines.get(i);
                int y = (i - from) * ROW, wide = line.right.isEmpty() ? 0 : p.width(line.right), end = lines.size() > most ? WIDE - 7 : WIDE;
                p.text(line.left, 0, y, end - wide - 4, line.color);
                if (wide > 0) p.text(line.right, end - wide, y, wide, line.tint);
            }
            if (lines.size() <= most) return;
            int thumb = room * most / lines.size();
            p.box(WIDE - 3, (room - thumb) * from / (lines.size() - most), 3, thumb).cut(1).fill(t.bar);
        });
    }

    boolean mapped() { return mapped; }

    private Node map(int id, List<Source> spots) {
        mapped = true;
        WorldMap atlas = WorldMap.get();
        Source first = spots.getFirst();
        String near = atlas.world().near(first.x(), first.z()), where = spots.size() > 8 ? spots.size() + " places" : first.x() + ", " + first.z() + (near.isEmpty() ? "" : " near " + near);
        Node map = Node.stack().grow(1).key("map").says("Map", "Map", where, "Click to copy the coordinates").act(() -> ui.copy(first.x() + " " + first.y() + " " + first.z())).grip(atlas.view);
        return map.paint(p -> {
            int w = map.width(), h = map.height();
            atlas.paint(p, 0, 0, w, h, 3);
            atlas.guide(spots.stream().map(spot -> new World.Spot(id, spot.name(), spot.type(), World.Layer.QUESTS, spot.x(), spot.y(), spot.z())).toList());
            p.box(0, 0, w, h).cut(3).ring(alpha(t.trimLit, .8));
            int wide = Math.min(w - 10, p.width(where) + 8);
            atlas.cover(0, map.left() + 4, map.top() + h - 16, wide, 12);
            p.part(6000);
            p.box(4, h - 16, wide, 12).cut(1).fill(alpha(t.ink, .86));
            p.text(where, 8, h - 14, wide - 8, Theme.TEXT);
        });
    }

    private static String value(Stat s, boolean signed) {
        String end = s.percent() ? "%" : "", plus = signed && s.max() > 0 && s.min() >= 0 ? "+" : "";
        if (s.min() == s.max()) return plus + s.max() + end;
        return s.min() >= 0 || s.max() > 0 ? plus + s.min() + " to " + plus + s.max() + end : s.max() + " to " + s.min() + end;
    }

    static String word(String raw) {
        String text = raw.replace('_', ' ').toLowerCase(Locale.ROOT);
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
