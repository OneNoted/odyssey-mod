package odyssey.level;

import odyssey.ui.Thing;

public record Quest(String id, Thing thing, String text, long done, long goal, State state, int coins, String other, long days, long all, String side, String note, boolean swaps) {
    public enum State { OPEN, DONE, EARNED, JOIN, JOINED, COUNTS }

    boolean over() { return state == State.DONE || state == State.EARNED; }
    double share() { return goal <= 0 ? 0 : (double) done / goal; }
    String told() { return !other.isEmpty() && done < goal && days >= all ? other : text; }
}
