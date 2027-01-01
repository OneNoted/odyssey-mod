package odyssey.ui;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

public final class Patience {
    private static final int KIND = 2;
    private static final long CALM = 600_000;
    private static final List<String> BUTTON = List.of("still no", "it's greyed out for a reason blubby", "clicking harder doesn't help, I checked", "what did this button ever do to you",
        "okay wait I think it moved", "JOKE JOKE JOKE", "I can do this all day, I'm a button", "wadahel do you WANT from me", "AAAAAAAAAAAAAAAAAAAAAAAAAAAA",
        "fine, I shall inform the button department posthaste", "they said no");
    private static final Map<String, List<String>> LINES = Map.of(
        "Too expensive", List.of("still too expensive", "the price did not change while you were clicking", "have you tried uhh playing the game", "love the confidence tho",
            "this is a shop not a charity blubby", "okay fine it's yours", "JOKE JOKE JOKE", "I'm calling the bank", "the bank is laughing", "GO DO A RAID"),
        "Not connected", List.of("still not connected", "I'm trying okay", "have you tried turning the internet off and on", "I'm a button not an electrician", "AAAAAAAAAAAAAAAAAAAAAAAAAAAA",
            "okay that helped neither of us"),
        "slow_down", List.of("STILL too fast, this is a guild chat not a typing test", "okay speedrunner", "wadahel is so urgent", "you and the enter key need some time apart",
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAA see I can spam too", "I WILL take the keyboard away", "they read it the first time I promise"),
        "too_long", List.of("still too long, nobody is reading all that", "happy for you tho. or sorry that happened", "is this a message or a novel", "publish it, get an agent, leave me out of this",
            "I shall have it bound in leather posthaste"),
        "here", List.of("slash. then g", "it's two characters blubby", "I believe in you", "SLASH. G.", "okay at this point I'm impressed"),
        "value", List.of("still not it.", "are you just guessing?", "I literally just told you.", "this is a settings command not a slot machine.", "okay one more time, slowly."));

    private final LongSupplier clock;
    private final Map<String, Integer> tries = new HashMap<>();
    private final Map<String, Long> last = new HashMap<>();

    public Patience() { this(System::currentTimeMillis); }
    Patience(LongSupplier clock) { this.clock = clock; }

    public String button(String lock, String key) {
        String line = next("button " + key + " " + lock, LINES.getOrDefault(lock, BUTTON));
        return line == null ? lock : line;
    }

    public String answer(String kind, String plain) {
        String line = kind != null && LINES.containsKey(kind) ? next(kind, LINES.get(kind)) : null;
        return line == null ? plain : line;
    }

    public String remind(String kind, String plain) {
        String line = answer(kind, "");
        return line.isEmpty() ? plain : line + " " + plain;
    }

    private String next(String about, List<String> lines) {
        long now = clock.getAsLong();
        Long before = last.put(about, now);
        if (before == null || now - before > CALM) tries.remove(about);
        int count = tries.merge(about, 1, Integer::sum);
        return count <= KIND ? null : lines.get(Math.min(count - KIND, lines.size()) - 1);
    }
}
