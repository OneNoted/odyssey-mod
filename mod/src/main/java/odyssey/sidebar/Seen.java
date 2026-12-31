package odyssey.sidebar;

public final class Seen {
    private static final long LONG = 500_000_000L;
    private long frame, last = -1, at = Long.MIN_VALUE;
    private boolean counted;

    public void frame() { frame++; }

    public void drawn(long now) {
        counted = frame != last;
        last = frame;
        at = now;
    }

    public boolean lately(long now, int frames) { return last >= 0 && (now - at < LONG || counted && frame - last <= frames); }
}
