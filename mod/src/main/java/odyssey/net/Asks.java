package odyssey.net;

import java.util.UUID;
import java.util.function.Consumer;

public interface Asks {
    String OFFLINE = "offline";

    void ask(Wire.Action action, Consumer<String> answer);

    static Wire.Action buy(String item, long revision, int price) { return new Wire.Action(id(), "buy", null, item, null, null, null, revision, price, null); }
    static Wire.Action wear(String slot, String item) { return new Wire.Action(id(), "wear", slot, item, null, null, null, null, null, null); }

    static Wire.Action swap(String quest) { return new Wire.Action(id(), "swap", null, null, null, quest, null, null, null, null); }
    static Wire.Action join(String event) { return new Wire.Action(id(), "join", null, null, null, null, event, null, null, null); }
    static Wire.Action finish(String kind) { return new Wire.Action(id(), "finish", null, null, null, null, null, null, null, kind); }

    static String reason(String refusal) {
        return switch (refusal) {
            case OFFLINE -> "Not connected";
            case "too_expensive" -> "Too expensive";
            case "unavailable" -> "Not available anymore";
            case "not_owned" -> "You don't own it";
            case "already_owned" -> "You already own it";
            case "offer_changed" -> "The price changed";
            case "no_access" -> "You don't have access";
            case "swap_already_used" -> "One swap a day";
            case "already_started" -> "You already started it";
            case "quest_ended", "quest_unavailable" -> "This quest is over";
            case "no_other_activity" -> "Nothing to swap it for";
            case "slow_down" -> "Wait a few seconds";
            default -> "That didn't work";
        };
    }

    private static String id() { return UUID.randomUUID().toString(); }
}
