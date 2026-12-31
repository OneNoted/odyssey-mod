package odyssey.sidebar;

import java.util.List;

public record Shelf(int left, int top, int columns, int rows, int[] order, int free, Box field) {
    public static final int CELL = 18, GAP = 2, EDGE = 5, FIELD = 17, LEAST = 3;

    static Shelf of(Box area, List<Box> taken, int most, int lines, boolean onLeft) {
        int columns = Math.min(most, (area.w() + GAP - 2 * EDGE) / CELL);
        if (columns < LEAST) return null;
        int across = columns * CELL - GAP, left = onLeft ? area.x() + EDGE : area.right() - EDGE - across, low = area.bottom() - EDGE - FIELD;
        Box field = new Box(left, low, across, FIELD);
        for (boolean moved = true; moved;) {
            moved = false;
            for (Box one : taken) if (one.meets(field)) {
                field = new Box(left, one.y() - GAP - FIELD, across, FIELD);
                moved = true;
            }
        }
        if (field.y() < area.y() + area.h() / 2) field = new Box(left, low, across, FIELD);
        int room = field.y() - area.y() - 2 * EDGE + GAP, rows = Math.min(lines, room / CELL);
        if (rows < LEAST) return null;
        int top = area.y() + EDGE + (room - rows * CELL) / (rows < lines ? 2 : 1), free = 0;
        int[] order = new int[rows * columns];
        for (int cell = 0; cell < order.length; cell++) {
            Box box = new Box(left + cell % columns * CELL - 1, top + cell / columns * CELL - 1, CELL, CELL);
            order[cell] = taken.stream().anyMatch(box::meets) ? -1 : free++;
        }
        return free < Math.max(LEAST * LEAST, columns) ? null : new Shelf(left, top, columns, rows, order, free, field);
    }

    int item(int cell, int row, int count) {
        if (cell < 0 || cell >= order.length || order[cell] < 0) return -1;
        int item = row * columns + order[cell];
        return item < count ? item : -1;
    }

    int cell(int item, int row) {
        int wanted = item - row * columns;
        if (wanted >= 0 && wanted < free) for (int cell = 0; cell < order.length; cell++) if (order[cell] == wanted) return cell;
        return -1;
    }

    int last(int count) { return Math.max(0, (count - free + columns - 1) / columns); }
    int page() { return Math.max(1, free / columns); }
    int high() { return rows * CELL; }
    int right() { return left + columns * CELL - GAP; }
    boolean covered(double x, double y) {
        int column = (int) Math.floor((x - left + 1) / CELL), line = (int) Math.floor((y - top + 1) / CELL);
        return column >= 0 && column < columns && line >= 0 && line < rows && order[line * columns + column] < 0;
    }
}
