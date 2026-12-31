package odyssey.map;

import java.io.IOException;
import java.nio.ByteBuffer;

public interface Source {
    int SIDE = 256, BYTES = SIDE * SIDE * 4;

    record Grid(int left, int top, int columns, int rows, int levels) {
        int columns(int level) { return columns + (1 << level) - 1 >> level; }
        int rows(int level) { return rows + (1 << level) - 1 >> level; }

        int first(int level) {
            int first = 0;
            for (int i = 0; i < level; i++) first += columns(i) * rows(i);
            return first;
        }

        int tile(int level, int column, int row) { return first(level) + row * columns(level) + column; }
        int tiles() { return first(levels); }
    }

    Grid grid();

    boolean has(int tile);

    int version(int tile);

    void read(int level, int column, int row, ByteBuffer out) throws IOException;
}
