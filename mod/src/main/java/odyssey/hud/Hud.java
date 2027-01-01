package odyssey.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import odyssey.settings.Settings;

public final class Hud {
    public enum Over { WORLD, CONTAINER, SCREEN }

    public static final int SLOTS = 3;
    final List<Element> elements = List.of(new Compass(), new Shopping(), new Where(), new Notices(), new NextDoor(), new Pinned());
    private final Keeper keeper;
    private final AtomicReference<Keeper.Loaded> loaded = new AtomicReference<>();
    private History history;
    private List<Box> covered = List.of(), dark = List.of();
    private Over over = Over.WORLD;
    private boolean changed, touched, read, unsaved, chose;
    private Boolean pendingPin;
    private final History.State start;
    private String back = Settings.HUD_BACK.get();

    public Hud(Keeper keeper) {
        this.keeper = keeper;
        start = new History.State(0, List.of(first(false), first(true), quiet()));
        history = new History(start);
        if (keeper != null) keeper.read(start, loaded::set);
        Goals.listen(this::save);
        Tracked.listen(this::pin);
        Tracked.shown(false);
    }

    private static Layout first(boolean war) {
        return new Layout(Map.of(1, new Place(1, 0, 0, 57, 100, true), 2, new Place(0, 0, 8, 8, 100, !war), 3, new Place(2, 0, 8, 60, 100, war),
            4, new Place(2, 0, 3, 3, 100, true), 5, new Place(0, 1, 8, 0, 100, war), Pinned.CODE, new Place(0, 0, 8, war ? 8 : 94, 100, false)));
    }

    private static Layout quiet() {
        Layout out = first(false);
        for (int code : new int[] {1, 2}) out = out.with(code, out.get(code).shown(false));
        return out;
    }

    Place first(int code) { return start.layouts().get(slot()).get(code); }
    Layout first() { return start.layouts().get(slot()); }

    private void take(Keeper.Loaded saved) {
        List<Layout> layouts = new ArrayList<>(history.now().layouts());
        for (int i = 0; i < SLOTS; i++) {
            if (layouts.get(i).equals(start.layouts().get(i))) layouts.set(i, saved.layouts().get(i));
        }
        history = new History(new History.State(chose ? slot() : saved.slot(), layouts));
        List<Goals.Goal> mine = Goals.all();
        Goals.load(saved.goals());
        for (Goals.Goal goal : mine) if (!Goals.has(goal.name())) Goals.toggle(goal);
        read = true;
        if (pendingPin == null) Tracked.load(saved.quests());
        else pin(pendingPin);
        layoutChanged();
        if (unsaved) save();
    }

    public void load() {
        Keeper.Loaded saved = loaded.getAndSet(null);
        if (saved != null) take(saved);
    }

    public void tick(Around now) {
        load();
        changed |= !back.equals(back = Settings.HUD_BACK.get());
        for (Element element : elements) if (layout().get(element.code).shown() || editing()) changed |= element.look(now);
    }

    boolean editing() { return touched; }

    void editing(boolean on) {
        touched = on;
        changed = true;
    }

    public void cover(List<Box> places) {
        if (covered.equals(places)) return;
        covered = places;
        changed = true;
    }

    public void over(Over now) {
        changed |= over != now;
        over = now;
    }

    boolean hides(Element element) { return over == Over.SCREEN || over == Over.CONTAINER && !element.helps(); }
    boolean alone() { return over == Over.WORLD; }

    public void dark(List<Box> places) {
        if (dark.equals(places)) return;
        dark = places;
        changed = true;
    }

    boolean covers(Box box) { return box.hits(covered); }
    boolean darkens(Box box) { return box.hits(dark); }
    boolean changed() { return changed; }
    void seen() { changed = false; }

    public Spot rewards(int wide, int high, int dot) { return Spot.of(layout().get(Notices.CODE), wide, high, dot, odyssey.level.Corner.Example.TALL); }
    public int slot() { return history.now().slot(); }
    public Layout layout() { return history.now().layout(); }
    boolean can(int way) { return history.can(way); }

    private void layoutChanged() {
        Tracked.shown(layout().get(Pinned.CODE).shown());
        changed = true;
    }

    void set(Layout next) {
        history.add(history.now().with(next));
        layoutChanged();
    }

    private void pin(boolean on) {
        if (keeper != null && !read) {
            pendingPin = on;
            return;
        }
        pendingPin = null;
        Place place = layout().get(Pinned.CODE);
        if (place.shown() != on) set(layout().with(Pinned.CODE, place.shown(on)));
        save();
    }

    void step(int way) { if (history.step(way)) layoutChanged(); }

    public void slot(int slot) {
        chose = true;
        history.slot(Math.clamp(slot, 0, SLOTS - 1));
        layoutChanged();
        save();
    }

    void save() {
        unsaved = !read;
        if (keeper != null && read) keeper.write(Keeper.snapshot(history.now(), Goals.all(), Tracked.kept()));
    }


    public void flush() {
        if (keeper == null) return;
        keeper.flush();
        load();
        keeper.flush();
    }
}
