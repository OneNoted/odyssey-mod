package odyssey.hud;

import java.util.function.Consumer;

public final class Tracked {
    private static volatile String kept = "";
    private static volatile boolean shown;
    private static Consumer<Boolean> show = on -> {};

    private Tracked() {}

    public static String id() { return shown ? kept : ""; }

    public static synchronized void keep(String quest) {
        load(quest);
        show.accept(!kept.isEmpty());
    }

    static synchronized void forget() {
        kept = "";
        show.accept(shown);
    }

    public static String kept() { return kept; }
    static void shown(boolean on) { shown = on; }
    static void load(String quest) { kept = quest == null || quest.chars().anyMatch(Character::isISOControl) ? "" : quest; }
    static void listen(Consumer<Boolean> then) { show = then; }
}
