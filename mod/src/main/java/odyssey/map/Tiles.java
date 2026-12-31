package odyssey.map;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import odyssey.map.Source.Grid;
import odyssey.ui.Chart;

public final class Tiles {
    public interface Upload { void put(ByteBuffer pixels, int x, int y, int side); }

    private static final class Job implements Runnable {
        final Tiles owner;
        final ByteBuffer pixels = ByteBuffer.allocateDirect(Source.BYTES);
        int level, column, row, tile, version, age;
        boolean good;

        Job(Tiles owner) { this.owner = owner; }

        @Override
        public void run() {
            try {
                owner.source.read(level, column, row, pixels);
                pixels.clear();
                good = true;
            } catch (IOException | RuntimeException broken) {
                Worker.problems.accept("Could not read a piece of the map: " + broken);
                good = false;
            }
            owner.done.add(this);
        }
    }

    public static final int WIDE = 4096, TALL = 2048, ACROSS = WIDE / Source.SIDE, SLOTS = ACROSS * TALL / Source.SIDE;
    private static final int JOBS = 12, MOST = 96, EACH = 2;
    private static final long BUDGET = 1_000_000;
    private final Source source;
    private final Grid grid;
    private final int[] slots, holds = new int[SLOTS], versions = new int[SLOTS], used = new int[SLOTS];
    private final boolean[] waiting;
    private final ArrayBlockingQueue<Job> done = new ArrayBlockingQueue<>(JOBS);
    private final Job[] free = new Job[JOBS];
    private int idle = JOBS, turn, shown, spare, age;
    private boolean settled;
    public static int uploads, busiest;

    Tiles(Source source) {
        this.source = source;
        grid = source.grid();
        slots = new int[grid.tiles()];
        waiting = new boolean[grid.tiles()];
        Arrays.fill(slots, -1);
        Arrays.fill(holds, -1);
        for (int i = 0; i < JOBS; i++) free[i] = new Job(this);
    }

    boolean settled() { return settled; }
    public int shown() { return shown; }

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
            int slot = job.good && job.age == age ? slot(job.tile) : -1;
            if (slot >= 0) {
                to.put(job.pixels, slot % ACROSS * Source.SIDE, slot / ACROSS * Source.SIDE, Source.SIDE);
                versions[slot] = job.version;
                uploads++;
                busiest = Math.max(busiest, i + 1);
            }
            waiting[job.tile] = false;
            free[idle++] = job;
        }
    }

    private int slot(int tile) {
        if (slots[tile] >= 0) return slots[tile];
        int best = 0;
        for (int i = 0; i < SLOTS; i++) {
            if (holds[i] < 0) {
                best = i;
                break;
            }
            if (used[i] < used[best]) best = i;
        }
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
        settled = true;
        double zoom = view.pixels(), left = (x0 - view.left()) / zoom, top = (y0 - view.top()) / zoom, right = (x1 - view.left()) / zoom, bottom = (y1 - view.top()) / zoom;
        int level = Math.clamp(Math.round(-Math.log(zoom) / Math.log(2)), 0, grid.levels() - 1);
        while (level < grid.levels() - 1 && covered(level, left, top, right, bottom) > MOST) level++;
        shown = 0;
        spare = SLOTS - JOBS - covered(level, left, top, right, bottom) - covered(grid.levels() - 1, left, top, right, bottom);
        want(grid.levels() - 1, left, top, right, bottom);
        boolean whole = want(level, left, top, right, bottom);
        settled &= whole;
        if (!whole) for (int above = grid.levels() - 1; above > level; above--) draw(chart, above, left, top, right, bottom);
        if (!whole && level > 0) draw(chart, level - 1, left, top, right, bottom);
        draw(chart, level, left, top, right, bottom);
        for (int i = shown; i < Chart.TILES; i++) chart.hide(i);
    }

    private int side(int level) { return Source.SIDE << level; }
    private int column(int level, double x) { return Math.clamp((int) Math.floor((x - grid.left()) / side(level)), 0, grid.columns(level) - 1); }
    private int row(int level, double z) { return Math.clamp((int) Math.floor((z - grid.top()) / side(level)), 0, grid.rows(level) - 1); }
    private int covered(int level, double left, double top, double right, double bottom) { return (column(level, right) - column(level, left) + 1) * (row(level, bottom) - row(level, top) + 1); }

    private boolean want(int level, double left, double top, double right, double bottom) {
        boolean whole = true;
        for (int row = row(level, top); row <= row(level, bottom); row++) for (int column = column(level, left); column <= column(level, right); column++) {
            int tile = grid.tile(level, column, row), slot = slots[tile], version = source.version(tile);
            if (!source.has(tile)) continue;
            if (slot >= 0) used[slot] = turn;
            else whole = false;
            if ((slot < 0 || versions[slot] != version) && !waiting[tile] && idle > 0) {
                Job job = free[--idle];
                job.level = level;
                job.column = column;
                job.row = row;
                job.tile = tile;
                job.version = version;
                job.age = age;
                waiting[tile] = true;
                Worker.run(job);
            }
        }
        return whole;
    }

    private void draw(Chart chart, int level, double left, double top, double right, double bottom) {
        for (int row = row(level, top); row <= row(level, bottom); row++) for (int column = column(level, left); column <= column(level, right) && shown < Chart.TILES; column++) {
            int slot = slots[grid.tile(level, column, row)];
            if (slot < 0 || used[slot] != turn && spare-- <= 0) continue;
            used[slot] = turn;
            int u = slot % ACROSS * Source.SIDE, v = slot / ACROSS * Source.SIDE;
            chart.tile(shown++, grid.left() + column * side(level), grid.top() + row * side(level), side(level), u, v, u + Source.SIDE, v + Source.SIDE);
        }
    }
}
