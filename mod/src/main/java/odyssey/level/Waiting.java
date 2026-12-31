package odyssey.level;

public final class Waiting {
    private int great, small;
    private long shards;

    public void level(int level) {
        if (Show.great(level)) great = Math.max(great, level);
        else small = Math.max(small, level);
    }

    public void shards(int amount) { shards = Math.min(Integer.MAX_VALUE, shards + Math.max(0, amount)); }

    public void again(Show show) {
        if (show.body()) level(show.amount);
        else shards(show.amount);
    }

    public boolean sky() { return great > 0 || shards > 0; }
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
        if (shards > 0) {
            int amount = (int) shards;
            shards = 0;
            return Show.shards(amount, still);
        }
        return null;
    }

    public void clear() {
        great = small = 0;
        shards = 0;
    }
}
