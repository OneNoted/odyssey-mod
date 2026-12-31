package odyssey.map;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

public final class Held {
    public record Seen(int x, int z, byte[] colors, short[] tops, byte[] depths) {}

    static final int MOST = 2048, KNOWN = 3;
    private final Deque<Seen> waiting = new ArrayDeque<>();
    private final Set<Long> known = new HashSet<>();
    private int walk = -1;
    private boolean sure;

    public int waiting() { return waiting.size(); }

    public boolean see(Seen seen, int walk, boolean proven, Painted land) {
        turn(walk);
        if (!sure && land.matches(seen)) known.add((long) seen.x() << 32 | seen.z() & 0xFFFFFFFFL);
        if (proven || known.size() >= KNOWN) trust(walk, land);
        if (sure) land.paint(seen);
        else {
            waiting.add(seen);
            if (waiting.size() > MOST) waiting.poll();
        }
        return sure;
    }

    public void trust(int walk, Painted land) {
        turn(walk);
        sure = true;
        waiting.forEach(land::paint);
        waiting.clear();
    }

    public void turn(int now) {
        if (now == walk) return;
        walk = now;
        known.clear();
        sure = false;
        waiting.clear();
    }
}
