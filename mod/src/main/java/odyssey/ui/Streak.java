package odyssey.ui;

public final class Streak {
    private static final long MOST = 1_000_000_000L;
    private long first, last;
    private boolean any;

    public boolean starts(long now) {
        boolean fresh = !any || now - last > MOST;
        if (fresh) first = now;
        last = now;
        any = true;
        return fresh;
    }

    public boolean lasts() { return last - first > MOST; }
}
