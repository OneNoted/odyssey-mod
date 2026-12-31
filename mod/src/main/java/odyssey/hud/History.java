package odyssey.hud;

import java.util.ArrayList;
import java.util.List;

final class History {
    record State(int slot, List<Layout> layouts) {
        State { layouts = List.copyOf(layouts); }

        Layout layout() { return layouts.get(slot); }

        State with(Layout layout) {
            List<Layout> next = new ArrayList<>(layouts);
            next.set(slot, layout);
            return new State(slot, next);
        }
    }

    private static final int MOST = 500;
    private final List<State> all = new ArrayList<>();
    private int at;

    History(State start) { all.add(start); }

    State now() { return all.get(at); }

    void add(State next) {
        if (next.equals(now())) return;
        all.subList(at + 1, all.size()).clear();
        all.add(next);
        if (all.size() > MOST) all.removeFirst();
        at = all.size() - 1;
    }

    void slot(int slot) { all.set(at, new State(slot, now().layouts)); }

    boolean step(int way) {
        if (at + way < 0 || at + way >= all.size()) return false;
        at += way;
        return true;
    }

    boolean can(int way) { return at + way >= 0 && at + way < all.size(); }
}
