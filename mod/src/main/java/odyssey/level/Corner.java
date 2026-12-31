package odyssey.level;

import static odyssey.ui.Color.alpha;
import static odyssey.ui.Color.mix;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;
import odyssey.Brand;
import odyssey.hud.Box;
import odyssey.hud.Spot;
import odyssey.ui.Theme;
import odyssey.ui.Thing;

public final class Corner {
    public interface Letters {
        int width(String text);
        void text(String text, int x, int y, int color, float seen);
    }

    public interface Heard { void heard(Sign pop, double share, boolean done); }

    public static final int MOST = 3;
    static final float GATHER = .12f, STAY = 2, LEAVE = .22f, FINISH = .4f, BURST = .3f, FOLD = .2f, HOP = .09f;
    private static final int WAITING = 12, PAD = 6, BAR = 30, POP = 19, GAP = 2, EDGE = 3, SMALL = 21, LARGE = 33, SHARD = 9, TRACK = 56, LINE = 18, CLEAR = 4, WHITE = Tint.WHITE;
    public static final int WIDEST = 180;
    private static final String MORE = "…";
    private final List<Row> rows = new ArrayList<>(), queue = new ArrayList<>();
    private final Comet comet;
    private final Theme theme;
    private final Heard heard;
    private float stay = 5;
    private boolean still;
    private float drawn;

    public interface Word { void write(String text, int x, int y, int color, float seen); }

    private record Written(ToIntFunction<String> wide, List<Runnable> words, Word word) implements Letters {
        @Override
        public int width(String text) { return wide.applyAsInt(text); }

        @Override
        public void text(String text, int x, int y, int color, float seen) { if (word != null) words.add(() -> word.write(text, x, y, color, seen)); }
    }

    public static Letters letters(ToIntFunction<String> width) { return letters(width, List.of(), null); }
    public static Letters letters(ToIntFunction<String> width, List<Runnable> words, Word word) { return new Written(width, words, word); }

    public static final class Example {

        public static final int TALL = BAR + GAP + POP + 1;
        private static final float THEN = 3;
        private final Dots under = new Dots(), over = new Dots();
        private final List<Runnable> words = new ArrayList<>();
        private final Corner corner = new Corner(Brand.MAIN, Brand.ACCENT, (pop, share, done) -> {});

        public Example() {
            corner.ways(true, 1e9f);
            corner.progress("e", "raid", "Four guild raids", 1, 3, 4);
            corner.pop(null, Sign.SHARD, "Boat race", "", 40);
            corner.tick(0, true);
            corner.tick(THEN / 3, true);
        }

        public int wide(ToIntFunction<String> width) { return corner.room(letters(width)).w(); }

        public Dots draw(int side, int wide, ToIntFunction<String> width, Word word) {
            words.clear();
            corner.paint(under.clear(), over.clear(), letters(width, words, word), THEN / 3, 0, 0, new Spot(side, false, side == 0 ? 0 : side == 1 ? wide / 2 : wide, 0, 1, true), 0);
            return under;
        }

        public void words() { words.forEach(Runnable::run); }
    }

    static final class Row {
        final String id, text;
        final Sign sign;
        final Thing thing;
        final boolean bar;
        String reward = "", shown = "";
        int room = -1;
        boolean paid;
        long by, done, goal, before, landed, gained;
        int strength, joined;
        float power;
        float born = -1, launch = -1, hit = -1, last, gone = -1, finished = -1, y = Float.NaN;

        Row(String id, Sign sign, String text) {
            this.id = id;
            this.sign = sign;
            this.text = text;
            thing = null;
            bar = false;
        }

        Row(String id, Thing thing, String text) {
            this.id = id;
            this.thing = thing;
            this.text = text;
            sign = Sign.TICK;
            bar = true;
        }

        String fit(Letters letters, int now) {
            if (now == room) return shown;
            room = now;
            shown = text;
            if (text.isEmpty() || letters.width(text) <= now) return shown;
            int end = text.length();
            while (end > 0 && letters.width(text.substring(0, end).stripTrailing() + MORE) > now) end = text.offsetByCodePoints(end, -1);
            return shown = text.substring(0, end).stripTrailing() + MORE;
        }

        float folded(float now) { return finished < 0 ? 0 : Math.clamp((now - finished - FINISH) / FOLD, 0, 1); }
        int tall(float now) { return bar ? Math.round(BAR + (POP - BAR) * ease(folded(now))) : POP; }
        boolean flies(float now) { return launch >= 0 && now >= launch; }
    }

    public Corner(int main, int accent, Heard heard) {
        this.heard = heard;
        comet = new Comet(main, accent);
        theme = new Theme(main, accent, false);
    }

    public void ways(boolean still, float stay) {
        this.still = still;
        this.stay = stay;
    }

    public boolean isEmpty() { return rows.isEmpty() && queue.isEmpty(); }
    public boolean showing() { return !rows.isEmpty(); }
    List<Row> rows() { return rows; }
    int waiting() { return queue.size(); }

    static int below(List<Box> taken, int left, int right, int start, int gap, int tall, int lowest) {
        int top = start;
        for (int i = 0; i <= taken.size(); i++) {
            int now = top;
            for (Box box : taken) if (box.x() < right && box.right() > left && box.y() < now + tall && box.bottom() > now) top = Math.max(top, box.bottom() + gap);
            if (top == now) break;
        }
        return top > lowest ? -1 : top;
    }

    public Box room(Letters letters) {
        int widest = 0, tall = 1;
        for (Row row : rows) {
            widest = Math.max(widest, row.bar ? Math.max(wide(row, letters), narrow(row, letters)) : narrow(row, letters));
            tall += (row.bar ? BAR : POP) + GAP;
        }
        return new Box(0, 0, widest, tall);
    }

    public static Spot place(List<Box> taken, Spot wanted, int wide, int high, Box room) {
        int w = room.w() * wanted.dot(), h = room.h() * wanted.dot();
        return within(free(taken, within(wanted, wide, high, w, h), wide, high, w, h), wide, high, w, h);
    }

    private static Spot within(Spot spot, int wide, int high, int w, int h) {
        int left = spot.across() == 0 ? 0 : spot.across() == 1 ? w / 2 : w, x = Math.max(left, Math.min(spot.x(), wide - w + left));
        int above = spot.up() ? h : 0, y = Math.max(above, Math.min(spot.y(), high - h + above));
        return new Spot(spot.across(), spot.up(), x, y, spot.dot(), spot.shown());
    }

    private static Spot free(List<Box> taken, Spot chosen, int wide, int high, int w, int h) {
        int gap = EDGE * chosen.dot();
        List<Box> seen = taken.stream().map(box -> new Box(chosen.across() == 0 ? wide - box.right() : box.x(), chosen.up() ? high - box.bottom() : box.y(), box.w(), box.h())).toList();
        int start = chosen.up() ? high - chosen.y() : chosen.y(), lowest = Math.max(start, high * 2 / 5);
        if (chosen.across() == 1) {
            int top = below(seen, chosen.x() - w / 2, chosen.x() - w / 2 + w, start, gap, h, lowest);
            return top < 0 ? chosen : at(chosen, chosen.x(), top, high);
        }
        int own = chosen.across() == 0 ? wide - chosen.x() : chosen.x();
        List<Integer> edges = new ArrayList<>(List.of(own));
        seen.stream().map(box -> box.x() - gap).filter(edge -> edge < own).sorted(Comparator.reverseOrder()).forEach(edges::add);
        for (int edge : edges) {
            int left = edge - w, top = below(seen, left, edge, start, gap, h, lowest);
            boolean clear = left > wide / 2 + CLEAR * gap || top + h < high / 2 - CLEAR * gap;
            if (top >= 0 && (edge == own || left >= wide / 3 && clear)) return at(chosen, chosen.across() == 0 ? wide - edge : edge, top, high);
        }
        return chosen;
    }

    private static Spot at(Spot chosen, int x, int top, int high) { return new Spot(chosen.across(), chosen.up(), x, chosen.up() ? high - top : top, chosen.dot(), chosen.shown()); }

    public void clear() {
        rows.clear();
        queue.clear();
    }

    public void progress(String id, String icon, String text, long by, long done, long goal) {
        if (goal <= 0 || text == null) return;
        long now = Math.clamp(done, 0, goal);
        Row row = find(id, true);
        if (row == null) {
            row = add(new Row(id, Quests.thing(icon), text));
            row.before = Math.clamp(now - Math.max(0, by), 0, goal);
            row.done = row.landed = row.before;
        }
        row.goal = goal;
        row.done = Math.max(row.done, now);
        row.by += Math.max(0, by);
        row.strength++;
    }

    public void card(String id, String text, int coins, boolean alone) {
        Row row = id == null ? null : find(id, true);
        if (row == null) {
            if (alone) pop(null, Sign.TICK, text, "", coins);
        } else {
            if (coins > 0) row.reward = "+" + Amount.text(coins);
        }
    }

    public void pop(String id, Sign sign, String text, String when, int coins) {
        if (text.isEmpty() && coins <= 0) return;
        Row same = null;
        for (List<Row> all : List.of(rows, queue)) for (Row row : all) if (!row.bar && row.sign == sign && row.text.equals(text) && (coins > 0 || row.reward.equals(when)) && row.gone < 0) same = row;
        if (same == null) same = add(new Row(id, sign, text));
        same.by += coins;
        if (coins <= 0) same.reward = when;
        same.strength = 1;
        if (same.by > 0) {
            same.reward = "+" + Amount.text(same.by);
            same.paid = true;
        }
    }

    private Row add(Row row) {
        if (queue.size() == WAITING) queue.remove(queue.stream().filter(old -> !old.bar).findFirst().orElse(queue.getFirst()));
        queue.add(row);
        return row;
    }

    private Row find(String id, boolean bar) {
        if (id == null) return null;
        for (List<Row> all : List.of(rows, queue)) for (Row row : all) if (row.bar == bar && id.equals(row.id) && row.gone < 0) return row;
        return null;
    }

    public void tick(float now, boolean may, boolean seen) {
        if (seen) tick(now, may);
        else clear();
    }

    void tick(float now, boolean may) {
        rows.removeIf(row -> row.gone >= 0 && now - row.gone >= LEAVE);
        while (may && rows.size() < MOST && !queue.isEmpty()) start(next(), now);
        float strike = -1;
        for (Row row : rows) {
            if (row.bar) strike = flight(row, now, strike, may);
            else if (row.strength > 0) {
                row.strength = 0;
                row.last = now;
            }
            if (row.gone < 0 && row.launch < 0 && row.strength == 0 && now - row.last >= (row.bar ? STAY : stay)) row.gone = now;
        }
    }

    private Row next() {
        for (Row row : queue) if (row.bar) {
            queue.remove(row);
            return row;
        }
        return queue.removeFirst();
    }

    private void start(Row row, float now) {
        row.born = row.last = now;
        int at = rows.size();
        if (row.bar) for (at = 0; at < rows.size() && rows.get(at).bar; ) at++;
        rows.add(at, row);
        if (!row.bar) heard.heard(row.sign, 0, false);
    }

    private float flight(Row row, float now, float strike, boolean may) {
        if (row.strength > 0 && row.launch < 0 && may) {
            row.launch = strike >= 0 ? strike : now + GATHER;
            row.joined = 0;
        }
        if (row.launch < 0) return strike;
        if (row.strength > 0) {
            row.joined += row.strength;
            row.strength = 0;
        }
        row.power = row.done >= row.goal ? 4 : Math.min(3, 3 * (float) Math.sqrt((row.done - row.landed) / (double) row.goal) + .4f * (row.joined - 1));
        float lands = still ? now : row.launch + Comet.FLIGHT;
        if (now < lands) return row.launch + HOP;
        row.before = (long) shown(row, now);
        row.landed = row.done;
        row.gained = row.by;
        row.hit = row.last = lands;
        if (still) row.before = row.done;
        row.launch = -1;
        boolean full = row.done >= row.goal;
        if (full && row.finished < 0) row.finished = still ? row.hit - FINISH - FOLD : row.hit + Comet.COOL;
        if (full) row.last = Math.max(row.last, row.finished + FINISH);
        heard.heard(null, row.done / (double) row.goal, full);
        return strike;
    }

    private static double shown(Row row, float now) {
        if (row.hit < 0) return row.before;
        double part = Math.clamp((now - row.hit) / Comet.COOL, 0, 1);
        return row.before + (row.landed - row.before) * (1 - Math.pow(1 - part, 3));
    }

    private static String right(Row row, boolean ended, long gained) { return !row.bar || ended ? row.reward : gained > 0 ? "+" + Amount.text(gained) : ""; }

    private static boolean gem(Row row, boolean ended) { return row.bar ? ended && !row.reward.isEmpty() : row.paid && row.sign != Sign.SHARD; }

    private static int room(Row row, Letters letters, boolean ended) {
        String text = right(row, ended, row.by);
        return text.isEmpty() ? 0 : letters.width(text) + (gem(row, ended) ? SHARD : 0) + (row.text.isEmpty() ? 0 : 6);
    }

    private static int wide(Row row, Letters letters) { return Math.clamp(LARGE + Math.max(letters.width(row.text) + room(row, letters, false), count(row, letters) + 5 + TRACK) + PAD - 1, narrow(row, letters), WIDEST); }

    private static int narrow(Row row, Letters letters) { return Math.min(WIDEST, SMALL + letters.width(row.text) + room(row, letters, row.bar) + PAD - 1); }

    private static int track(Row row, Letters letters, int wide) { return wide - LARGE - PAD - count(row, letters) - 5; }

    private static int count(Row row, Letters letters) {
        String goal = " / " + Amount.text(row.goal);
        return Math.max(letters.width(Amount.text(row.goal) + goal), row.goal < 10_000 ? 0 : Math.max(letters.width("888M" + goal), letters.width("8.8M" + goal)));
    }

    private static float ease(float t) { return t * t * (3 - 2 * t); }

    public void paint(Dots under, Dots over, Letters letters, float now, int screenWide, int screenTall, Spot spot, int tier) {
        int y = spot.y(), widest = 0;
        float near = 1 - (float) Math.exp(-Math.max(0, now - drawn) * 18);
        drawn = now;
        for (Row row : rows) if (row.bar) widest = Math.max(widest, wide(row, letters));
        for (Row row : rows) {
            int w = row.bar ? Math.round(widest + (narrow(row, letters) - widest) * ease(row.folded(now))) : narrow(row, letters);
            int left = left(spot, w), to = spot.up() ? y - row.tall(now) : y;
            if (Float.isNaN(row.y) || still) row.y = to;
            row.y += (to - row.y) * near;
            if (Math.abs(to - row.y) < .5f) row.y = to;
            int kick = still || row.hit < 0 ? 0 : kick(now - row.hit);
            row(under, letters, row, now, left + kick, Math.round(row.y) - kick, w);
            if (!still && row.finished >= 0) burst(over, left, Math.round(row.y), w, row.tall(now), now - row.finished);
            if (row.gone < 0) y += (row.tall(now) + GAP) * (spot.up() ? -1 : 1);
        }
        if (still) return;
        for (Row row : rows) if (row.bar) {
            int x = left(spot, widest) + LARGE, w = track(row, letters, widest);
            float from = x + (float) (w * Math.clamp(row.before / (double) row.goal, 0, 1)), level = Math.round(row.y) + LINE + Quests.BAR / 2;
            if (row.flies(now)) {
                float end = x + (float) (w * share(row, now)), fx = screenWide / 2f, fy = screenTall / 2f, dx = end - fx, dy = level - fy, far = Math.max(1, (float) Math.hypot(dx, dy)), off = screenTall * .15f * (far < screenTall * .3f ? (far + screenTall * .2f) / (screenTall * .15f) : 1);
                comet.fly(over, fx + dx / far * off, fy + dy / far * off, end, level, now - row.launch, tier, row.power);
            } else if (row.hit >= 0) comet.hit(over, from, x + (float) (w * Math.clamp(row.landed / (double) row.goal, 0, 1)), level, now - row.hit, tier, row.power, theme.a);
        }
    }

    private static int left(Spot spot, int wide) { return spot.across() == 0 ? spot.x() : spot.across() == 1 ? spot.x() - wide / 2 : spot.x() - wide; }

    private static int kick(float time) { return time < 0 ? 0 : time < .08f ? 1 : 0; }

    private void burst(Dots out, int x, int y, int w, int h, float time) {
        if (time < 0 || time >= BURST) return;
        float t = time / BURST;
        int grown = Math.round(1 + 6 * (1 - (1 - t) * (1 - t))), thick = 1, color = alpha(mix(WHITE, Sign.TICK.color, Math.min(1, t * 2)), 1 - t);
        out.add(x - grown + 1, y - grown, w + 2 * grown - 2, thick, color);
        out.add(x - grown + 1, y + h + grown - thick, w + 2 * grown - 2, thick, color);
        out.add(x - grown, y - grown + 1, thick, h + 2 * grown - 2, color);
        out.add(x + w + grown - thick, y - grown + 1, thick, h + 2 * grown - 2, color);
    }

    private static double share(Row row, float now) { return Math.clamp(shown(row, now) / row.goal, 0, 1); }

    private void row(Dots out, Letters letters, Row row, float now, int x, int y, int w) {
        int h = row.tall(now);
        float seen = Math.min(1, (now - row.born) / .1f) * (row.gone < 0 ? 1 : 1 - (now - row.gone) / LEAVE), beat = row.hit < 0 || still ? 0 : Math.max(0, 1 - (now - row.hit) / .18f);
        if (still) seen = row.gone < 0 ? 1 : seen;
        if (seen <= 0) return;
        out.seen(seen);
        boolean full = row.finished >= 0 && now >= row.finished;
        int end = x + w - PAD;
        float folded = !row.bar ? 1 : still ? row.folded(now) : ease(row.folded(now)), large = Math.max(0, 1 - 2 * folded), small = Math.max(0, 2 * folded - 1), since = now - row.hit;
        boolean ended = row.bar && folded >= .5f;
        panel(out, x, y, w, h, full ? Sign.TICK.color : theme.a, beat);
        if (large > 0) Sign.thing(out.seen(seen * large), row.thing, x + 17, y + h / 2, 2);
        if (small > 0) row.sign.paint(out.seen(seen * small), x + 3, y + 5);
        out.seen(seen);
        int start = x + Math.round(LARGE + (SMALL - LARGE) * Math.min(1, 2 * folded)), jump = still || row.hit < 0 ? 0 : since < .04f ? 1 : since < .1f ? 2 : since < .16f ? 1 : 0;
        letters.text(row.fit(letters, end - start + 1 - room(row, letters, ended)), start, y + 6, WHITE, seen);
        String right = right(row, ended, row.gained);
        boolean coins = row.bar || row.paid;
        int at = end - letters.width(right) + 1;
        if (!right.isEmpty()) letters.text(right, at, y + 6 - (ended ? 0 : jump), coins && (ended || !row.bar) || beat > 0 ? WHITE : theme.soft, seen);
        if (gem(row, ended)) Sign.SHARD.paint(out, at - SHARD - 2, y + 5);
        if (large > 0) {
            int down = y + LINE - Math.round(folded * 4);
            String count = Amount.text(row.goal > 1000 ? (long) shown(row, now) : row.landed) + " / " + Amount.text(row.goal);
            letters.text(count, end - letters.width(count) + 1, down - 1 - jump, row.hit >= 0 && since < .5f ? WHITE : theme.soft, seen * large);
            bar(out.seen(seen * large), x + LARGE, down, track(row, letters, w), row, now, full);
        }
        out.seen(1);
    }

    private void panel(Dots out, int x, int y, int w, int h, int tone, float beat) {
        int edge = mix(theme.trim, mix(tone, WHITE, .5), beat);
        out.add(x + 1, y, w - 2, 1, edge);
        out.add(x + 1, y + h - 1, w - 2, 1, edge);
        out.add(x, y + 1, 1, h - 2, edge);
        out.add(x + w - 1, y + 1, 1, h - 2, edge);
        out.add(x + 1, y + 1, w - 2, h - 2, alpha(mix(Tint.BLACK, tone, beat * .4), .95));
    }

    private void bar(Dots out, int x, int y, int w, Row row, float now, boolean full) {
        double share = share(row, now);
        int filled = share <= 0 ? 0 : Math.max(1, (int) Math.round(w * share)), old = (int) Math.round(w * Math.clamp(row.before / (double) row.goal, 0, 1)), thick = Quests.BAR;
        out.add(x, y, w, thick, theme.lit);
        for (int from = 0; from < filled; from += 4) out.add(x + from, y, Math.min(4, filled - from), thick, mix(theme.low(full), theme.high(full), Math.min(1, from / Math.max(1f, filled - 4))));
        float heat = row.hit < 0 || still ? 0 : Math.max(0, 1 - (now - row.hit) / .9f);
        if (heat > 0 && filled > old) {
            int glow = heat > .6f ? WHITE : alpha(mix(theme.high(full), WHITE, heat / .6), heat / .6);
            out.add(x + old, y - 1, filled - old, 1, alpha(glow, heat * .55));
            out.add(x + old, y, filled - old, thick, glow);
            out.add(x + old, y + thick, filled - old, 1, alpha(glow, heat * .55));
        }
        if (filled > 0 && filled < w) out.add(x + filled - 1, y, 1, thick, WHITE);
        if (row.finished < 0 || still) return;
        float sweep = (now - row.finished) / .26f;
        if (sweep > 0 && sweep < 1) out.add(x + (int) (sweep * (w - 8)), y, 8, thick, alpha(WHITE, .8));
    }
}
