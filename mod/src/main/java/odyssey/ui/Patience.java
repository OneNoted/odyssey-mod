package odyssey.ui;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

public final class Patience {
    private static final int KIND = 2;
    private static final long CALM = 600_000;
    private static final List<String> BUTTON = List.of("still no", "it's grey on purpose", "I felt that one too", "I'm a button, this is my whole day", "I've told the other buttons about you",
        "they'd like you to stop", "we held a vote", "it was unanimous");
    static final Map<String, List<String>> LINES = Map.of(
        "Too expensive", List.of("still too expensive", "clicking isn't money", "the price didn't move", "I've noted your interest", "I've started a file", "the file has a page two",
            "legal has the file now", "legal says do a raid"),
        "Not connected", List.of("still not connected", "I'm not the router", "that did nothing too", "nothing to report", "I'll be here"),
        "Say what went wrong first", List.of("still nothing written", "it's a bug report, it needs a bug", "\"it's broken\" would be a start", "I can't send them an empty page",
            "I sent them an empty page", "they said it looks fine"),
        "slow_down", List.of("still too fast, it's a guild chat not a typing test", "I'm sure it was urgent", "they read the first one", "they've read all of them",
            "they're discussing it in another chat", "I've been asked to pass on their silence"),
        "too_long", List.of("still too long", "nobody is going to read that, I didn't", "at this length it needs an index", "I sent it to a publisher", "they passed"),
        "here", List.of("/g. slash, then g", "it's two characters", "take your time", "I've cleared my afternoon"),
        "value", List.of("still not it.", "also no.", "creative, but no.", "I can tell you're skipping this next part.", "same as last time."));

    private final LongSupplier clock;
    private final Map<String, Integer> tries = new HashMap<>();
    private final Map<String, Long> last = new HashMap<>();

    public Patience() { this(System::currentTimeMillis); }
    Patience(LongSupplier clock) { this.clock = clock; }

    public String button(String lock, String key) {
        return next("button " + key + " " + lock, LINES.getOrDefault(lock, BUTTON));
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
