package odyssey.level;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;
import odyssey.net.Model;
import odyssey.net.Wire;

public final class News {
    public interface Heard {
        void level(int level, int coins);
        void cheer(String person);
        void shards(String text, int amount);
        void card(String id, String text, int amount);
        void progress(String id, String icon, String text, long by, long done, long goal);
        void event(String text, String start);
        void gift(String from);
        void fresh();
    }

    private static String state, person;

    private News() {}

    public static void tell(Wire.News news, Supplier<Model.Snapshot> now, Heard heard) {
        if (news instanceof Model.Access access && !(Objects.equals(state, access.state()) && Objects.equals(person, access.person()))) {
            state = access.state();
            person = access.person();
            heard.fresh();
        }
        if (!(news instanceof Model.Moment moment)) return;
        switch (moment.kind()) {
            case "level" -> {
                if (moment.level() != null) heard.level(moment.level(), moment.coins() == null ? 0 : moment.coins());
            }
            case "cheer" -> {
                if (moment.from() != null) heard.cheer(moment.from());
            }
            case "coins" -> {
                if (moment.coins() != null) heard.shards(some(moment.text()), moment.coins());
                else if (moment.text() != null) heard.card(null, moment.text(), 0);
            }
            case "card" -> heard.card(moment.id(), some(moment.text()), moment.coins() == null ? 0 : moment.coins());
            case "progress" -> {
                if (moment.id() != null && moment.by() != null && moment.done() != null && moment.goal() != null) heard.progress(moment.id(), moment.icon(), some(moment.text()), moment.by(), moment.done(), moment.goal());
            }
            case "event" -> {
                if (moment.text() != null) heard.event(moment.text(), moment.starts_at());
            }
            case "gift" -> {
                Model.Person from = moment.from() == null ? null : now.get().people().get(moment.from());
                heard.gift(from == null ? "" : from.name());
            }
            default -> {}
        }
    }

    public static String when(String start, ZonedDateTime now) {
        try {
            ZonedDateTime at = Instant.parse(start == null ? "" : start).atZone(now.getZone());
            String day = at.toLocalDate().equals(now.toLocalDate()) ? "" : at.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " ";
            return "%s%02d:%02d".formatted(day, at.getHour(), at.getMinute());
        } catch (DateTimeParseException unknown) {
            return "";
        }
    }

    public static String gift(String from) { return from.isEmpty() ? "A gift" : "A gift from " + from; }

    private static String some(String text) { return text == null ? "" : text; }
}
