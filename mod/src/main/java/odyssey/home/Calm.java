package odyssey.home;

import odyssey.net.Standing;

public final class Calm {
    private static final long GRACE = 5_000_000_000L;
    private Standing shown = Standing.AWAY;
    private long left;
    private boolean leaving;

    public Standing show(Standing real, long now) {
        boolean blip = shown == Standing.CONNECTED && (real == Standing.CONNECTING || real == Standing.UNREACHABLE || real == Standing.REFUSED);
        if (blip && !leaving) left = now;
        leaving = blip;
        if (!blip || now - left >= GRACE) {
            shown = real;
            leaving = false;
        }
        return shown;
    }
}
