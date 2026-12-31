package odyssey.map;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.function.Supplier;

final class Ground implements Source {
    private static final int DOWN = (Painted.GRID.top() - Terrain.GRID.top()) / SIDE;
    private final Supplier<Terrain> terrain;
    private final Supplier<Painted> painted;

    Ground(Supplier<Terrain> terrain, Supplier<Painted> painted) {
        this.terrain = terrain;
        this.painted = painted;
    }

    @Override
    public Grid grid() { return Terrain.GRID; }

    @Override
    public boolean has(int tile) { return version(tile) != 0; }

    @Override
    public int version(int tile) {
        Terrain land = terrain.get();
        Painted own = painted.get();
        int out = land == null ? 0 : land.version(tile);
        if (own == null) return out;
        Grid mine = Terrain.GRID, theirs = Painted.GRID;
        int level = 0;
        while (level < mine.levels() - 1 && tile >= mine.first(level + 1)) level++;
        int at = tile - mine.first(level), column = at % mine.columns(level), row = at / mine.columns(level);
        int from = Math.floorDiv((row << level) - DOWN, 1 << level), to = Math.floorDiv((row + 1 << level) - DOWN - 1, 1 << level);
        for (int z = Math.max(0, from); z <= Math.min(to, theirs.rows(level) - 1); z++) out += own.version(theirs.tile(level, column, z));
        return out;
    }

    @Override
    public void read(int level, int column, int row, ByteBuffer out) throws IOException {
        Terrain land = terrain.get();
        Painted own = painted.get();
        if (land != null) land.read(level, column, row, out);
        else for (int i = 0; i < BYTES; i += 8) out.putLong(i, 0);
        if (own != null) own.under(level, column, row, DOWN, out);
    }
}
