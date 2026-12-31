package odyssey.sidebar;

final class Flow {
    private Flow() {}

    static int[] cells(boolean[] rich, int columns) {
        int[] out = new int[rich.length];
        int at = 0;
        for (int i = 0; i < rich.length; i++) {
            if (rich[i] && at % columns > 0) at += columns - at % columns;
            out[i] = at;
            at += rich[i] ? columns : 1;
        }
        return out;
    }

    static int nearest(int[] cells, boolean[] rich, int columns, double x, double y) {
        int best = -1;
        double least = Double.MAX_VALUE;
        for (int i = 0; i < cells.length; i++) {
            double across = rich[i] ? 0 : x - cells[i] % columns - .5, down = y - cells[i] / columns - .5, away = across * across + down * down * 4;
            if (away >= least) continue;
            least = away;
            best = i;
        }
        return best;
    }
}
