package odyssey.map;

import java.util.List;
import odyssey.ui.Grip;
import odyssey.ui.Lens;

public final class View extends Lens implements Grip {
    private enum Mode { REST, HELD, GLIDE, ZOOM, FLY }
    record Room(int left, int top, int wide, int tall, int above) {}

    static final double CLOSEST = .875;
    private static final double SLOW = 4.2, QUICK = 17, STEP = .25;
    private Mode mode = Mode.REST;
    private World world = new World(null);
    private Room room = new Room(0, 0, 1, 1, 0);
    private double x, z, far, fromX, fromZ, fromFar, toX, toZ, toFar, speedX, speedZ, speed, rate, awayX, awayZ, rise, turn, start, moved;
    private int aside;
    private boolean whole;

    static double snap(double far) { return Math.round((far - STEP / 2) / STEP) * STEP + STEP / 2; }
    private static double log(double value) { return Math.log(value) / Math.log(2); }

    void room(Room room) { this.room = room; }
    void aside(int dots) { aside = dots; }

    void bounds(World world) {
        this.world = world;
        if (whole && mode == Mode.REST) all();
    }

    public double x() { return x; }
    public double z() { return z; }
    public double far() { return far; }
    boolean held() { return mode == Mode.HELD; }
    double scale() { return Math.pow(2, far); }
    double worldX(double at) { return x + (at - room.wide / 2.0) / scale(); }
    double worldZ(double at) { return z + (at - room.tall / 2.0) / scale(); }

    private double farthest() {
        double across = room.wide / (double) (world.maxX - world.minX), down = (room.tall - room.above) / (double) (world.maxZ - world.minZ);
        return log(Math.min(across, down)) - .08;
    }

    private double fitting(double far) { return Math.clamp(snap(far), farthest(), CLOSEST); }
    private double middle() { return (world.minZ + world.maxZ - room.above / Math.pow(2, farthest())) / 2; }

    void all() {
        place((world.minX + world.maxX) / 2.0, middle(), farthest());
        whole = true;
    }

    void home(double now) { fly((world.minX + world.maxX) / 2.0, middle(), farthest(), now); }

    void show(double x, double z, double far, double now) {
        double twice = 2 * Math.pow(2, fitting(far));
        fly(x + aside / twice, z - room.above / twice, far, now);
    }

    double[] around(List<int[]> boxes, int least) {
        int x0 = Integer.MAX_VALUE, z0 = x0, x1 = Integer.MIN_VALUE, z1 = x1;
        for (int[] box : boxes) {
            x0 = Math.min(x0, box[0]);
            z0 = Math.min(z0, box[1]);
            x1 = Math.max(x1, box[2]);
            z1 = Math.max(z1, box[3]);
        }
        double across = (room.wide - aside) / Math.max(least, (x1 - x0) * 1.3), down = (room.tall - room.above) / Math.max(least / 2.0, (z1 - z0) * 1.4);
        return new double[] {(x0 + x1) / 2.0, (z0 + z1) / 2.0, log(Math.min(across, down))};
    }

    private void stand(double x, double z) {
        this.x = Math.clamp(x, world.minX, world.maxX);
        this.z = Math.clamp(z, world.minZ, world.maxZ);
    }

    void place(double x, double z, double far) {
        whole = false;
        mode = Mode.REST;
        this.far = fitting(far);
        stand(x, z);
    }

    private void begin(Mode next, double now) {
        mode = next;
        start = now;
        fromX = x;
        fromZ = z;
        whole = false;
    }

    void update(double now, boolean still) {
        if (now < start) still = true;
        double t = Math.max(0, now - start);
        switch (mode) {
            case HELD -> {
                if (now < start) mode = Mode.REST;
            }
            case GLIDE -> {
                double k = still ? 0 : (1 - Math.exp(-SLOW * t)) / SLOW;
                stand(fromX + speedX * k, fromZ + speedZ * k);
                if (still || Math.hypot(speedX, speedZ) * Math.exp(-SLOW * t) * scale() < 1) mode = Mode.REST;
            }
            case ZOOM -> {
                double decay = still || t > .8 ? 0 : Math.exp(-QUICK * t), push = speed + QUICK * fromFar;
                far = toFar + (fromFar + push * t) * decay;
                rate = (speed - QUICK * push * t) * decay;
                if (decay == 0) mode = Mode.REST;
                stand(toX - awayX / scale(), toZ - awayZ / scale());
            }
            case FLY -> {
                double s = still ? 1 : Math.min(1, t / turn), done = s * s * s * (s * (s * 6 - 15) + 10);
                stand(fromX + (toX - fromX) * done, fromZ + (toZ - fromZ) * done);
                far = fromFar + (toFar - fromFar) * done - rise * 4 * done * (1 - done);
                if (s >= 1) mode = Mode.REST;
            }
            default -> {}
        }
    }

    public void fly(double toX, double toZ, double toFar, double now) {
        update(now, false);
        begin(Mode.FLY, now);
        fromFar = far;
        this.toX = Math.clamp(toX, world.minX, world.maxX);
        this.toZ = Math.clamp(toZ, world.minZ, world.maxZ);
        this.toFar = fitting(toFar);
        double screens = Math.hypot(this.toX - x, this.toZ - z) * Math.pow(2, (fromFar + this.toFar) / 2) / Math.max(room.wide, room.tall);
        rise = Math.max(0, log(Math.max(1, screens)));
        turn = Math.min(1.5, .4 + .25 * rise + .1 * Math.abs(this.toFar - fromFar));
    }

    public void pan(double dx, double dz, double now) {
        update(now, false);
        double fast = mode == Mode.GLIDE ? Math.exp(-SLOW * (now - start)) : 0;
        speedX = speedX * fast + dx * SLOW / scale();
        speedZ = speedZ * fast + dz * SLOW / scale();
        begin(Mode.GLIDE, now);
    }

    @Override
    public void take(float now) {
        update(now, false);
        begin(Mode.HELD, now);
        speedX = speedZ = 0;
        moved = now;
    }

    @Override
    public void pull(double dx, double dy, float now) {
        double goX = -dx / scale(), goZ = -dy / scale(), time = Math.max(.004, now - moved), most = 4000 / scale();
        stand(x + goX, z + goZ);
        speedX = speedX * .6 + .4 * Math.clamp(goX / time, -most, most);
        speedZ = speedZ * .6 + .4 * Math.clamp(goZ / time, -most, most);
        moved = now;
    }

    @Override
    public void leave(float now) {
        if (now - moved > .08f) speedX = speedZ = 0;
        begin(Mode.GLIDE, now);
    }

    @Override
    public void zoom(double lines, double atX, double atY, float now) {
        boolean zooming = mode == Mode.ZOOM;
        update(now, false);
        double goal = fitting((zooming ? toFar : far) + lines * STEP * 2);
        speed = zooming && mode == Mode.ZOOM ? rate : 0;
        awayX = atX - room.wide / 2.0;
        awayZ = atY - room.tall / 2.0;
        begin(Mode.ZOOM, now);
        toX = worldX(atX);
        toZ = worldZ(atY);
        toFar = goal;
        fromFar = far - goal;
    }

    public void zoom(double lines, float now) { zoom(lines, room.wide / 2.0, (room.tall + room.above) / 2.0, now); }

    @Override
    protected void aim(float now, boolean still, int dot) {
        update(now, still);
        zoom = (float) (scale() * dot);
        left = (float) ((room.left + room.wide / 2.0) * dot - x * zoom);
        top = (float) ((room.top + room.tall / 2.0) * dot - z * zoom);
    }

    float pixels() { return zoom; }
    float left() { return left; }
    float top() { return top; }
}
