package odyssey.level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;
import odyssey.Brand;
import odyssey.hud.Box;
import odyssey.hud.Spot;
import odyssey.ui.Art;
import odyssey.ui.Theme;
import odyssey.ui.Thing;

public final class Corner {
    public interface Letters {
        int width(String text);
        void text(String text, int x, int y, int color, float seen);
        void large(String text, int x, int y, int color, float seen);
    }

    public enum Sound { RISE, HIT, DONE, CLINK, LAST, POP }
    public interface Heard { void heard(Sound sound, double share); }

    public static final int MOST = 3;
    static final float GATHER = .12f, FLIGHT = .66f, STAY = 2.2f, LEAVE = .35f, PAYS = .5f, HOP = .09f, COOL = .3f, DROP = .62f, EACH = .14f, NOTE = .15f;
    private static final int WAITING = 12, PAD = 6, BAR = 32, POP = 18, COINS = 42, MANY = 7, UNDER = 7, EDGE = 3, SMALL = 21, LARGE = 33, TRACK = 88, NAME = 8, LINE = 21, THICK = 4, GAIN = 29, CLEAR = 4, WHITE = Tint.WHITE, LAVENDER = 0xFFE2CEFF;
    public static final int WIDEST = 210;
    private static final String MORE = "…";
    private static final String[][] TURNS = {
        {"..k..", ".kwk.", "kwhmk", "khhmk", "khcmk", "kccdk", ".kcdk", "..k.."}, {"...kk.", "..kwmk", ".kwhmk", "kwhmdk", "khcmk.", "kcdk..", ".kk..."},
        {".kkkk..", "kwhhlk.", "khhlmmk", "kccmmdk", ".kkkkk."}, {".kk...", "kwhk..", "khhmk.", "kchmmk", ".kcmdk", "..kddk", "...kk."}};
    private final List<Row> rows = new ArrayList<>(), queue = new ArrayList<>();
    private final Fall fall = new Fall();
    private final Theme theme;
    private final Heard heard;
    private float stay = 5, ticked, drawn;
    private boolean still, quiet, contrast;

    public interface Word { void write(String text, int x, int y, int scale, int color, float seen); }

    private record Written(ToIntFunction<String> wide, List<Runnable> words, Word word) implements Letters {
        @Override
        public int width(String text) { return wide.applyAsInt(text); }

        @Override
        public void text(String text, int x, int y, int color, float seen) { if (word != null) words.add(() -> word.write(text, x, y, 1, color, seen)); }

        @Override
        public void large(String text, int x, int y, int color, float seen) { if (word != null) words.add(() -> word.write(text, x, y, 2, color, seen)); }
    }

    public static Letters letters(ToIntFunction<String> width) { return letters(width, List.of(), null); }
    public static Letters letters(ToIntFunction<String> width, List<Runnable> words, Word word) { return new Written(width, words, word); }

    public static final class Example {
        public static final int TALL = BAR + POP + 1;
        private static final float THEN = 3;
        private final Dots dots = new Dots();
        private final List<Runnable> words = new ArrayList<>();
        private final Corner corner = new Corner(Brand.MAIN, Brand.ACCENT, (sound, share) -> {});

        public Example() {
            corner.ways(true, true, false, 1e9f);
            corner.progress("e", "raid", "Four guild raids", 1, 3, 4);
            corner.pop(null, Sign.EVENT, "Boat race", "20:00", 0);
            corner.tick(0, true);
            corner.tick(THEN / 3, true);
        }

        public int wide(ToIntFunction<String> width) { return corner.room(letters(width)).w(); }

        public Dots draw(int side, int wide, ToIntFunction<String> width, Word word) {
            words.clear();
            corner.paint(dots.clear(), letters(width, words, word), THEN / 3, wide, TALL, new Spot(side, false, side == 0 ? 0 : side == 1 ? wide / 2 : wide, 0, 1, true), false);
            return dots;
        }

        public void words() { words.forEach(Runnable::run); }
    }

    static final class Row {
        final String id, text;
        final Sign sign;
        final Thing thing;
        final boolean bar;
        String reward = "", shown = "";
        int room = -1, strength, joined, drops, fallen, risen;
        long by, done, goal, before, landed, gained, coins, target, counted;
        float power, struck, born = -1, launch = -1, hit = -1, rain, last, gone = -1, y = Float.NaN;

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

        boolean money() { return !bar && coins > 0; }
        int tall() { return bar ? BAR : coins > 0 ? COINS : POP; }
        long worth() { return drops == 0 ? 0 : counted + (target - counted) * fallen / drops; }
        float down(int drop) { return rain + DROP + EACH * drop; }
        boolean full() { return bar && hit >= 0 && landed >= goal; }
    }

    public Corner(int main, int accent, Heard heard) {
        this.heard = heard;
        theme = new Theme(main, accent, false);
    }

    public void ways(boolean still, boolean quiet, boolean contrast, float stay) {
        this.still = still;
        this.quiet = still || quiet;
        this.contrast = contrast;
        this.stay = stay;
    }

    public boolean isEmpty() { return rows.isEmpty() && queue.isEmpty() && fall.isEmpty(); }
    public Fall fall() { return fall; }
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
        int widest = 0, tall = UNDER;
        for (Row row : rows) {
            widest = Math.max(widest, wide(row, letters));
            tall += row.tall();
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
        fall.clear();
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
        } else row.coins += Math.max(0, coins);
    }

    public void pop(String id, Sign sign, String text, String when, int coins) {
        if (text.isEmpty() && coins <= 0) return;
        Row same = null;
        for (List<Row> all : List.of(rows, queue)) for (Row row : all) if (!row.bar && row.sign == sign && row.text.equals(text) && row.money() == coins > 0 && row.reward.equals(when) && row.gone < 0) same = row;
        if (same == null) same = add(new Row(id, sign, text));
        same.coins += Math.max(0, coins);
        same.reward = when;
        same.strength = 1;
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
            rain(row, now, may);
            if (row.gone < 0 && row.launch < 0 && row.strength == 0 && now - row.last >= (!quiet && (row.bar || row.coins > 0) ? STAY : stay)) row.gone = now;
        }
        fall.open(rows.stream().anyMatch(row -> row.gone < 0), Math.clamp(now - ticked, 0, .1f), still);
        ticked = now;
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
        if (!row.bar && row.coins == 0) heard.heard(Sound.POP, 0);
    }

    private float flight(Row row, float now, float strike, boolean may) {
        if (row.strength > 0 && row.launch < 0 && may) {
            row.launch = strike >= 0 ? strike : now + GATHER;
            row.joined = row.risen = 0;
        }
        if (row.launch < 0) return strike;
        if (row.strength > 0) {
            row.joined += row.strength;
            row.strength = 0;
        }
        row.power = row.done >= row.goal ? 1.35f : Math.min(1.15f, .85f + .3f * (float) Math.sqrt((row.done - row.landed) / (double) row.goal) + .05f * (row.joined - 1));
        float lands = quiet ? now : row.launch + FLIGHT;
        if (now < lands) {
            for (; strike < 0 && row.risen < 4 && now >= row.launch + NOTE * row.risen; row.risen++) heard.heard(Sound.RISE, row.risen / 3.0);
            return row.launch + HOP;
        }
        row.before = quiet ? row.done : (long) shown(row, now);
        row.landed = row.done;
        row.gained = row.by;
        row.by = 0;
        row.struck = row.power;
        row.hit = row.last = lands;
        row.launch = -1;
        heard.heard(row.done >= row.goal ? Sound.DONE : Sound.HIT, row.done / (double) row.goal);
        return strike;
    }

    private void rain(Row row, float now, boolean may) {
        land(row, now);
        if (row.coins > row.target && may && (row.bar ? row.full() : true) && row.fallen == row.drops) {
            row.counted = row.target;
            row.target = row.coins;
            row.drops = (int) Math.min(MANY - (row.bar ? 2 : 0), row.target - row.counted);
            row.fallen = 0;
            row.rain = quiet ? now - DROP - EACH * row.drops : row.bar ? Math.max(now, row.hit + PAYS) : now + (now == row.born ? .12f : 0);
        }
        if (row.drops == 0) return;
        row.last = Math.max(row.last, quiet ? row.last : row.down(row.drops - 1));
        land(row, now);
    }

    private void land(Row row, float now) {
        for (; row.fallen < row.drops && now >= row.down(row.fallen); row.fallen++) if (row.fallen == row.drops - 1 || !quiet) heard.heard(row.fallen == row.drops - 1 ? Sound.LAST : Sound.CLINK, (row.fallen + 1) / (double) row.drops);
    }

    private static double shown(Row row, float now) {
        if (row.hit < 0) return row.before;
        double part = Math.clamp((now - row.hit) / COOL, 0, 1);
        return row.before + (row.landed - row.before) * (1 - Math.pow(1 - part, 3));
    }

    private static int wide(Row row, Letters letters) {
        int text = letters.width(row.text);
        if (row.money()) return Math.min(WIDEST, Math.max(text, 2 * letters.width("+" + Amount.text(row.coins)) + 31) + 2 * PAD - 1);
        if (row.bar) return Math.min(WIDEST, LARGE + Math.max(text, TRACK + 5 + count(row, letters)) + PAD - 1);
        return Math.min(WIDEST, SMALL + text + (row.reward.isEmpty() ? 0 : letters.width(row.reward) + (row.text.isEmpty() ? 0 : 6)) + PAD - 1);
    }

    private static int track(Row row, Letters letters, int wide) { return wide - LARGE - PAD - count(row, letters) - 5; }

    private static int count(Row row, Letters letters) {
        String goal = " / " + Amount.text(row.goal);
        return Math.max(letters.width(Amount.text(row.goal) + goal), row.goal < 10_000 ? 0 : Math.max(letters.width("888M" + goal), letters.width("8.8M" + goal)));
    }

    private static float ease(float t) {
        float x = Math.clamp(t, 0, 1);
        return x * x * (3 - 2 * x);
    }

    static int jump(float born, float force) { return born <= 0 ? 0 : Math.round(2.2f * force * (float) (Math.exp(-born * 9) * Math.cos(born * 34))); }

    public void paint(Dots out, Letters letters, float now, int screenWide, int screenTall, Spot spot, boolean lit) {
        int y = spot.y(), left = Integer.MAX_VALUE, right = 0, top = Integer.MAX_VALUE, bottom = 0, bars = 0;
        float near = still ? 1 : 1 - (float) Math.exp(-Math.max(0, now - drawn) * 18);
        drawn = now;
        for (Row row : rows) if (row.bar) bars = Math.max(bars, wide(row, letters));
        for (Row row : rows) {
            int w = row.bar ? bars : wide(row, letters), at = left(spot, w), to = spot.up() ? y - row.tall() - UNDER : y;
            if (Float.isNaN(row.y) || still) row.y = to;
            row.y += (to - row.y) * near;
            if (Math.abs(to - row.y) < .5f) row.y = to;
            y += row.tall() * (spot.up() ? -1 : 1);
            if (row.gone >= 0) continue;
            left = Math.min(left, at);
            right = Math.max(right, at + w);
            top = Math.min(top, to);
            bottom = Math.max(bottom, to + row.tall() + (row.bar ? UNDER : 0));
        }
        fall.around(spot, screenWide, screenTall, left, top, right, bottom, near, contrast);
        for (Row row : rows) {
            int w = row.bar ? bars : wide(row, letters);
            float seen = still ? row.gone < 0 ? 1 : 0 : ease((now - row.born - .1f) / .25f) * (row.gone < 0 ? 1 : 1 - ease((now - row.gone) / LEAVE));
            if (row.bar) bar(out, letters, row, now, left(spot, w), Math.round(row.y), w, seen, lit);
            else if (row.coins > 0) coins(out, letters, row, now, left(spot, w), Math.round(row.y), w, seen);
            else small(out, letters, row, left(spot, w), Math.round(row.y), w, seen);
        }
    }

    private static int left(Spot spot, int wide) { return spot.across() == 0 ? spot.x() : spot.across() == 1 ? spot.x() - wide / 2 : spot.x() - wide; }

    private void small(Dots out, Letters letters, Row row, int x, int y, int w, float seen) {
        if (seen <= 0) return;
        int end = x + w - PAD, taken = row.reward.isEmpty() ? 0 : letters.width(row.reward);
        row.sign.paint(out.seen(seen), x + 3, y + NAME - 1);
        letters.text(row.fit(letters, end - x - SMALL + 1 - (taken == 0 ? 0 : taken + 6)), x + SMALL, y + NAME, WHITE, seen);
        if (taken > 0) letters.text(row.reward, end - taken + 1, y + NAME, soft(), seen);
        out.seen(1);
    }

    private int soft() { return contrast ? WHITE : theme.soft; }

    private void coins(Dots out, Letters letters, Row row, float now, int x, int y, int w, float seen) {
        int end = x + w - PAD;
        String name = row.fit(letters, w - 2 * PAD + 1);
        letters.text(name, end - letters.width(name) + 1, y + 32, soft(), seen);
        pile(out, letters, row, now, end, y + 29, 3, seen);
    }

    private void pile(Dots out, Letters letters, Row row, float now, int end, int floor, int most, float seen) {
        float since = row.fallen == 0 || quiet ? -1 : now - row.down(row.fallen - 1);
        boolean last = row.fallen == row.drops;
        int jolt = jump(since, last ? 1.5f : .7f), size = most == 3 && (last || since >= 0 && since < .07f) ? 3 : 2, across = end - 8 * most + 9 * most / 2, middle = floor - 9 * most / 2;
        if (row.worth() > 0 && seen > 0) {
            String much = "+" + Amount.text(row.worth());
            out.seen(seen).art(across - 9 * size / 2, floor - 9 * size + jolt, 9, 9, size, Art::edel);
            letters.large(much, end - 8 * most - 4 - 2 * letters.width(much) + 1, floor - 9 * most / 2 - 6 + jolt, WHITE, seen);
        }
        out.seen(1);
        if (quiet || row.drops == 0) return;
        for (int i = 0; i < row.drops; i++) {
            float age = now - row.rain - EACH * i, born = age - DROP;
            boolean hard = i == row.drops - 1;
            if (age <= 0 || born > (hard ? Fall.LINGERS : .7f)) continue;
            int[] at = fall.crystal(across, middle, i, born, DROP, hard ? most == 3 ? .95f : .8f : .3f);
            if (born >= 0 || at == null) continue;
            String[] art = TURNS[((int) (age * 15) + i) % TURNS.length];
            out.seen(seen).art(at[0] - art[0].length() / 2, at[1] - art.length / 2, art[0].length(), art.length, 1, (dx, dy) -> Art.edel(art[dy].charAt(dx)));
            out.seen(1);
        }
    }

    private void bar(Dots out, Letters letters, Row row, float now, int x, int y, int w, float seen, boolean lit) {
        int start = x + LARGE, end = x + w - PAD, line = y + LINE, track = track(row, letters, w);
        double from = Math.clamp(row.before / (double) row.goal, 0, 1), landed = Math.clamp(row.landed / (double) row.goal, 0, 1);
        float since = row.hit < 0 || quiet ? -1 : now - row.hit, paid = row.drops == 0 ? 0 : quiet ? 1 : ease((now - row.down(0) + .2f) / .2f), tip = start + (float) (track * landed), level = line + THICK / 2f;
        int close = jump(since, row.struck), far = jump(since - .035f, row.struck);
        fall.bar(start + close, line + close, track, THICK, (float) from, (float) landed, row.hit < 0 ? -1 : quiet ? 9 : since, seen * (1 - paid));
        if (row.launch >= 0 && now >= row.launch) fall.comet(start + (float) (track * Math.clamp(row.done / (double) row.goal, 0, 1)), level, now - row.launch - FLIGHT, FLIGHT, row.power);
        if (since >= 0 && since < Fall.LINGERS) fall.comet(tip, level, since, FLIGHT, row.struck);
        if (seen <= 0) return;
        Sign.thing(out.seen(seen), row.thing, x + 17 + far, y + 16 + far, 2);
        out.seen(1);
        letters.text(row.fit(letters, end - start + 1), start + close, y + NAME + close, WHITE, seen);
        String count = Amount.text(row.goal > 1000 ? (long) shown(row, now) : row.landed) + " / " + Amount.text(row.goal);
        letters.text(count, end - letters.width(count) + 1 + close, line - 2 + close - (since > .02f && since < .12f ? 1 : 0), since >= 0 && (since < .5f || row.full()) ? WHITE : soft(), seen * (1 - paid));
        if (row.drops > 0) pile(out, letters, row, now, end, y + BAR + 5, 2, seen);
        if (!lit) {
            out.seen(seen * (1 - paid)).add(start, line, track, THICK, theme.track);
            out.add(start, line, (int) Math.round(track * landed), THICK, theme.full(row.full()));
            out.seen(1);
        }
        if (since < 0 || since >= 1.5f || row.gained <= 0) return;
        String gain = "+" + Amount.text(row.gained);
        int half = letters.width(gain) / 2;
        letters.text(gain, Math.clamp(Math.round(tip) - half, start, Math.max(start, end - 2 * half)), y + GAIN - 3 + Math.round(3 * (1 - (float) Math.exp(-since * 7))), LAVENDER, seen * (1 - paid) * ease((since - .07f) / .1f) * (1 - ease((since - 1) / .5f)));
    }
}
