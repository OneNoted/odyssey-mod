package odyssey.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Goals {
    public record Need(String name, int count) {}
    public record Goal(String name, List<Need> needs) {
        public Goal { needs = List.copyOf(needs); }
    }

    private static final int MOST = 4;
    private static volatile List<Goal> all = List.of();
    private static Runnable changed = () -> {};

    private Goals() {}

    public static List<Goal> all() { return all; }
    public static boolean has(String name) { return all.stream().anyMatch(goal -> goal.name.equals(name)); }

    public static synchronized void toggle(Goal goal) {
        List<Goal> next = new ArrayList<>(all);
        if (!next.removeIf(one -> one.name.equals(goal.name))) {
            if (next.size() == MOST) next.removeFirst();
            next.add(goal);
        }
        all = List.copyOf(next);
        changed.run();
    }

    static synchronized void load(List<Goal> goals) { all = List.copyOf(goals); }
    static void listen(Runnable then) { changed = then; }

    public static String plain(String shown) {
        String text = shown.replaceAll("§.|\\[[^\\]]*\\]|[^\\p{L}\\p{N}' -]", "").strip().toLowerCase(Locale.ROOT);
        return text.startsWith("refined ") ? text.substring(8) : text;
    }
}
