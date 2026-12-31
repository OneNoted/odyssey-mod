package odyssey.level;

public final class Waiting {
    private int great, small;

    public void level(int level) {
        if (Show.great(level)) great = Math.max(great, level);
        else small = Math.max(small, level);
    }

    public void again(Show show) {
        level(show.amount);
    }

    public boolean sky() { return great > 0; }
    public boolean isEmpty() { return !sky() && small == 0; }

    public Show take(boolean still) {
        if (great > 0) {
            int level = great;
            great = 0;
            if (small < level) small = 0;
            return Show.level(level, still);
        }
        if (small > 0) {
            int level = small;
            small = 0;
            return Show.level(level, still);
        }
        return null;
    }

    public void clear() {
        great = small = 0;
    }
}
