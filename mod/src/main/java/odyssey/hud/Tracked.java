package odyssey.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import odyssey.settings.Settings;

public final class Tracked {
    private static volatile List<String> kept = List.of();
    private static volatile boolean shown;
    private static Consumer<Boolean> show = on -> {};

    private Tracked() {}

    public static boolean has(String quest) { return shown && kept.contains(quest); }
    public static boolean all() { return shown && Settings.HUD_QUESTS.get(); }

    public static synchronized void toggle(String quest) {
        if (!valid(quest)) return;
        Settings.HUD_QUESTS.set(false);
        List<String> next = new ArrayList<>(shown ? kept : List.of());
        if (!next.remove(quest)) next.add(quest);
        kept = List.copyOf(next);
        shown = !kept.isEmpty();
        show.accept(shown);
    }

    public static synchronized void all(boolean on) {
        Settings.HUD_QUESTS.set(on);
        kept = List.of();
        shown = on;
        show.accept(shown);
    }

    static synchronized void retain(List<String> ids) {
        if (ids.containsAll(kept)) return;
        kept = kept.stream().filter(ids::contains).toList();
        show.accept(shown);
    }

    private static boolean valid(String id) { return id != null && !id.isEmpty() && id.chars().noneMatch(Character::isISOControl); }
    static List<String> kept() { return kept; }
    static boolean shown() { return shown; }
    static void shown(boolean on) { shown = on; }
    static void load(List<String> quests) { kept = quests.stream().filter(Tracked::valid).distinct().toList(); }
    static void listen(Consumer<Boolean> then) { show = then; }
}
