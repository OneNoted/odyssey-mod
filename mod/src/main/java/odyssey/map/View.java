package odyssey.map;

import odyssey.ui.Grip;
import odyssey.ui.Lens;

public final class View extends Lens implements Grip {
    private enum Mode { REST, HELD, GLIDE, ZOOM, FLY }

    static final double CLOSEST = .875;
    private static final double SLOW = 4.2, QUICK = 17, STEP = .25, CURVE = 1.3;
    private Mode mode = Mode.REST;
    private double x, z, far, fromX, fromZ, fromFar, toX, toZ, toFar, speedX, speedZ, speed, rate, focusX, focusZ, awayX, awayZ, path, length, turn, start, moved;
    private int left0, top0, wide = 1, tall = 1;
    private int minX = -2560, minZ = -6656, maxX = 2048, maxZ = 0;

    static double snap(double far) { return Math.round((far - STEP / 2) / STEP) * STEP + STEP / 2; }

    void room(int left, int top, int width, int height) {
        left0 = left;
        top0 = top;
        wide = width;
        tall = height;
    }

    void bounds(int minX, int minZ, int maxX, int maxZ) {
        this.minX = minX;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxZ = maxZ;
    }

    public double x() { return x; }
    public double z() { return z; }
    public double far() { return far; }
    double scale() { return Math.pow(2, far); }
    double worldX(double at) { return x + (at - wide / 2.0) / scale(); }
    double worldZ(double at) { return z + (at - tall / 2.0) / scale(); }
    double farthest() { return snap(Math.log(Math.min(wide / (double) (maxX - minX), tall / (double) (maxZ - minZ))) / Math.log(2) - STEP); }

    void all() { place((minX + maxX) / 2.0, (minZ + maxZ) / 2.0, farthest()); }

    void place(double x, double z, double far) {
        mode = Mode.REST;
        this.far = Math.clamp(snap(far), farthest(), CLOSEST);
        this.x = Math.clamp(x, minX, maxX);
        this.z = Math.clamp(z, minZ, maxZ);
    }

    void update(double now, boolean still) {
        if (now < start) still = true;
        double t = Math.max(0, now - start);
        switch (mode) {
            case HELD -> {
                if (still && now < start) mode = Mode.REST;
            }
            case GLIDE -> {
                double k = still ? 0 : (1 - Math.exp(-SLOW * t)) / SLOW;
                x = Math.clamp(fromX + speedX * k, minX, maxX);
                z = Math.clamp(fromZ + speedZ * k, minZ, maxZ);
                if (still || Math.hypot(speedX, speedZ) * Math.exp(-SLOW * t) * scale() < 1) mode = Mode.REST;
            }
            case ZOOM -> {
                double decay = Math.exp(-QUICK * t), push = speed + QUICK * fromFar;
                far = still ? toFar : toFar + (fromFar + push * t) * decay;
                rate = still ? 0 : (speed - QUICK * push * t) * decay;
                if (still || t > .8) {
                    far = toFar;
                    mode = Mode.REST;
                }
                x = Math.clamp(focusX - awayX / scale(), minX, maxX);
                z = Math.clamp(focusZ - awayZ / scale(), minZ, maxZ);
            }
            case FLY -> {
                double s = still ? 1 : Math.min(1, t / turn);
                fly(s * s * s * (s * (s * 6 - 15) + 10));
                if (s >= 1) mode = Mode.REST;
            }
            default -> {}
        }
    }

    private void fly(double done) {
        double w0 = Math.pow(2, -fromFar), way = Math.hypot(toX - fromX, toZ - fromZ);
        if (done >= 1) {
            x = toX;
            z = toZ;
            far = toFar;
        } else if (way * Math.pow(2, Math.min(fromFar, toFar)) < 2) {
            x = fromX + (toX - fromX) * done;
            z = fromZ + (toZ - fromZ) * done;
            far = fromFar + (toFar - fromFar) * done;
        } else {
            double s = done * length, share = w0 / (CURVE * CURVE) * (Math.cosh(path) * Math.tanh(CURVE * s + path) - Math.sinh(path)) * room() / way;
            x = fromX + (toX - fromX) * share;
            z = fromZ + (toZ - fromZ) * share;
            far = fromFar - Math.log(Math.cosh(path) / Math.cosh(CURVE * s + path)) / Math.log(2);
        }
    }

    private double room() { return Math.max(wide, tall); }

    public void fly(double toX, double toZ, double toFar, double now) {
        update(now, false);
        fromX = x;
        fromZ = z;
        fromFar = far;
        this.toX = Math.clamp(toX, minX, maxX);
        this.toZ = Math.clamp(toZ, minZ, maxZ);
        this.toFar = Math.clamp(snap(toFar), farthest(), CLOSEST);
        double w0 = room() * Math.pow(2, -fromFar), w1 = room() * Math.pow(2, -this.toFar), way = Math.max(1e-6, Math.hypot(this.toX - x, this.toZ - z)), curve = CURVE * CURVE;
        double b0 = (w1 * w1 - w0 * w0 + curve * curve * way * way) / (2 * w0 * curve * way), b1 = (w1 * w1 - w0 * w0 - curve * curve * way * way) / (2 * w1 * curve * way);
        path = Math.log(-b0 + Math.sqrt(b0 * b0 + 1));
        length = (Math.log(-b1 + Math.sqrt(b1 * b1 + 1)) - path) / CURVE;
        turn = Double.isFinite(length) ? Math.clamp(length * .3, .35, 1.5) : .4;
        start = now;
        mode = Mode.FLY;
    }

    public void pan(double dx, double dz, double now) {
        update(now, false);
        double fast = mode == Mode.GLIDE ? Math.exp(-SLOW * (now - start)) : 0;
        speedX = speedX * fast + dx * SLOW / scale();
        speedZ = speedZ * fast + dz * SLOW / scale();
        glide(now);
    }

    private void glide(double now) {
        fromX = x;
        fromZ = z;
        start = now;
        mode = Mode.GLIDE;
    }

    @Override
    public void take(float now) {
        update(now, false);
        mode = Mode.HELD;
        start = now;
        speedX = speedZ = 0;
        moved = now;
    }

    @Override
    public void pull(double dx, double dy, float now) {
        double goX = -dx / scale(), goZ = -dy / scale(), time = Math.max(.004, now - moved), most = 4000 / scale();
        x = Math.clamp(x + goX, minX, maxX);
        z = Math.clamp(z + goZ, minZ, maxZ);
        speedX = speedX * .6 + .4 * Math.clamp(goX / time, -most, most);
        speedZ = speedZ * .6 + .4 * Math.clamp(goZ / time, -most, most);
        moved = now;
    }

    @Override
    public void leave(float now) {
        if (now - moved > .08f) speedX = speedZ = 0;
        glide(now);
    }

    @Override
    public void zoom(double lines, double atX, double atY, float now) {
        boolean zooming = mode == Mode.ZOOM;
        update(now, false);
        double goal = Math.clamp(snap((zooming ? toFar : far) + lines * STEP * 2), farthest(), CLOSEST);
        speed = zooming && mode == Mode.ZOOM ? rate : 0;
        awayX = atX - wide / 2.0;
        awayZ = atY - tall / 2.0;
        focusX = worldX(atX);
        focusZ = worldZ(atY);
        toFar = goal;
        fromFar = far - goal;
        start = now;
        mode = Mode.ZOOM;
    }

    public void zoom(double lines, float now) { zoom(lines, wide / 2.0, tall / 2.0, now); }

    @Override
    protected void aim(float now, boolean still, int dot) {
        update(now, still);
        zoom = (float) (scale() * dot);
        left = (float) ((left0 + wide / 2.0) * dot - x * zoom);
        top = (float) ((top0 + tall / 2.0) * dot - z * zoom);
    }

    float pixels() { return zoom; }
    float left() { return left; }
    float top() { return top; }
}
