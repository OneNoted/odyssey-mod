package odyssey.level;

public final class Waiting {
    private int great, small, coins;

    public void level(int level, int coins) {
        this.coins += coins;
        if (Show.great(level)) great = Math.max(great, level);
        else small = Math.max(small, level);
    }

    public void again(Show show) {
        level(show.amount, show.coins);
    }

    public boolean sky() { return great > 0; }
    public boolean isEmpty() { return !sky() && small == 0; }

    public Show take(boolean still) {
        if (great > 0) {
            int level = great;
            great = 0;
            if (small < level) small = 0;
            return Show.level(level, paid(), still);
        }
        if (small > 0) {
            int level = small;
            small = 0;
            return Show.level(level, paid(), still);
        }
        return null;
    }

    private int paid() {
        int all = coins;
        coins = 0;
        return all;
    }

    public void clear() {
        great = small = coins = 0;
    }
}
