package odyssey.ui;

public final class Turn implements Grip {
    private static final float IDLE = .55f, EASE = 3.2f, QUICK = 13;
    private float yaw = -.6f, pitch = .2f, spin, since, moved, zoom = 1, left, zoomed;
    private boolean held;

    public float yaw(float now, boolean still) {
        if (held || still) return yaw;
        float t = Math.max(0, now - since), k = (1 - (float) Math.exp(-EASE * t)) / EASE;
        return yaw + spin * k + IDLE * (t - k);
    }

    public float pitch() { return pitch; }
    public float zoom(float now, boolean still) { return still ? zoom : zoom + left * (float) Math.exp(-QUICK * Math.max(0, now - zoomed)); }

    @Override
    public void take(float now) {
        yaw = yaw(now, false);
        spin = 0;
        moved = now;
        held = true;
    }

    @Override
    public void pull(double x, double y, float now) {
        float turned = (float) x * .025f;
        yaw += turned;
        pitch = Math.clamp(pitch + (float) y * .018f, -1.3f, 1.3f);
        spin = spin * .6f + .4f * Math.clamp(turned / Math.max(.004f, now - moved), -14, 14);
        moved = now;
    }

    @Override
    public void leave(float now) {
        if (now - moved > .08f) spin = 0;
        since = now;
        held = false;
    }

    @Override
    public void zoom(double lines, double x, double y, float now) { zoomTo(Math.clamp(zoom + (float) lines * .3f, 1, 3), now); }

    public void zoomTo(float to, float now) {
        left = zoom(now, false) - to;
        zoom = to;
        zoomed = now;
    }
}
