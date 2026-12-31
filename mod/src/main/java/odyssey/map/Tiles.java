package odyssey.map;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import odyssey.ui.Chart;

public final class Tiles {
    public interface Upload { void put(ByteBuffer pixels, int x, int y, int side); }

    private static final class Job implements Runnable {
        final ByteBuffer pixels = ByteBuffer.allocateDirect(Terrain.BYTES);
        final Tiles owner;
        int level, column, row, tile, age;

        Job(Tiles owner) { this.owner = owner; }

        @Override
        public void run() {
            try {
                owner.land.read(level, column, row, pixels);
                pixels.clear();
            } catch (IOException | RuntimeException broken) {
                Worker.problems.accept("Could not read a piece of the map: " + broken);
                age = -1;
            }
            owner.done.add(this);
        }
    }

    public static final int WIDE = 4096, TALL = 2048;
    private static final int SIDE = Terrain.SIDE, ACROSS = WIDE / SIDE, SLOTS = ACROSS * TALL / SIDE, LAST = Terrain.LEVELS - 1, JOBS = 12, MOST = 96, EACH = 2;
    private static final long BUDGET = 1_000_000;
    private final Terrain land;
    private final int[] slots = new int[Terrain.tiles(Terrain.LEVELS)], holds = new int[SLOTS], used = new int[SLOTS];
    private final boolean[] waiting = new boolean[slots.length];
    private final ArrayBlockingQueue<Job> done = new ArrayBlockingQueue<>(JOBS), idle = new ArrayBlockingQueue<>(JOBS);
    private int turn, shown, spare, age;
    private double left, top, right, bottom;
    private boolean settled;

    Tiles(Terrain land) {
        this.land = land;
        for (int i = 0; i < JOBS; i++) idle.add(new Job(this));
        forget();
    }

    boolean settled() { return settled; }

    void forget() {
        age++;
        Arrays.fill(slots, -1);
        Arrays.fill(holds, -1);
    }

    public void send(Upload to) {
        long from = System.nanoTime();
        for (int i = 0; i < EACH || !settled && i < JOBS && System.nanoTime() - from < BUDGET; i++) {
            Job job = done.poll();
            if (job == null) return;
            int slot = job.age == age ? slot(job.tile) : -1;
            if (slot >= 0) to.put(job.pixels, slot % ACROSS * SIDE, slot / ACROSS * SIDE, SIDE);
            waiting[job.tile] = false;
            idle.add(job);
        }
    }

    private int slot(int tile) {
        int best = 0;
        for (int i = 0; i < SLOTS && holds[best] >= 0; i++) if (holds[i] < 0 || used[i] < used[best]) best = i;
        if (holds[best] >= 0) {
            if (used[best] >= turn - 1) return -1;
            slots[holds[best]] = -1;
        }
        holds[best] = tile;
        used[best] = turn;
        return slots[tile] = best;
    }

    void show(Chart chart, View view, int x0, int y0, int x1, int y1) {
        turn++;
        double zoom = view.pixels();
        left = (x0 - view.left()) / zoom;
        top = (y0 - view.top()) / zoom;
        right = (x1 - view.left()) / zoom;
        bottom = (y1 - view.top()) / zoom;
        int level = Math.clamp(Math.round(-Math.log(zoom) / Math.log(2)), 0, LAST);
        while (level < LAST && covered(level) > MOST) level++;
        shown = 0;
        spare = SLOTS - JOBS - covered(level) - covered(LAST);
        want(LAST);
        settled = want(level);
        for (int above = LAST; !settled && above > level; above--) draw(chart, above);
        if (!settled && level > 0) draw(chart, level - 1);
        draw(chart, level);
        for (int i = shown; i < Chart.TILES; i++) chart.hide(i);
    }

    private static int column(int level, double x) { return Math.clamp((int) Math.floor((x - Terrain.LEFT) / (SIDE << level)), 0, Terrain.columns(level) - 1); }
    private static int row(int level, double z) { return Math.clamp((int) Math.floor((z - Terrain.TOP) / (SIDE << level)), 0, Terrain.rows(level) - 1); }

    private int covered(int level) {
        return (column(level, right) - column(level, left) + 1) * (row(level, bottom) - row(level, top) + 1);
    }

    private boolean want(int level) {
        boolean whole = true;
        for (int row = row(level, top); row <= row(level, bottom); row++) for (int column = column(level, left); column <= column(level, right); column++) {
            int tile = Terrain.tile(level, column, row), slot = slots[tile];
            if (slot >= 0) used[slot] = turn;
            whole &= slot >= 0;
            Job job = slot >= 0 || waiting[tile] ? null : idle.poll();
            if (job == null) continue;
            job.level = level;
            job.column = column;
            job.row = row;
            job.tile = tile;
            job.age = age;
            waiting[tile] = true;
            Worker.run(job);
        }
        return whole;
    }

    private void draw(Chart chart, int level) {
        for (int row = row(level, top); row <= row(level, bottom); row++) for (int column = column(level, left); column <= column(level, right); column++) {
            int slot = slots[Terrain.tile(level, column, row)], side = SIDE << level;
            if (shown == Chart.TILES || slot < 0 || used[slot] != turn && spare-- <= 0) continue;
            used[slot] = turn;
            int u = slot % ACROSS * SIDE, v = slot / ACROSS * SIDE;
            chart.tile(shown++, Terrain.LEFT + column * side, Terrain.TOP + row * side, side, u, v, u + SIDE, v + SIDE);
        }
    }
}
