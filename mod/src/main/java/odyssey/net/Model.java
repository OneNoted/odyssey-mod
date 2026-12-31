package odyssey.net;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public final class Model {
    public record Account(String uuid, String name, Boolean main, String world, Boolean online) {
        public Account(String uuid, String name, Boolean main, String world) { this(uuid, name, main, world, null); }
    }
    public record Relay(long grant, String guild, List<String> roster) {
        public Relay { roster = roster == null ? List.of() : List.copyOf(roster); }
    }
    public record Access(String state, String person, List<Account> accounts, Boolean guild_chat, Relay relay, String until, String link, String guild) implements Wire.News {
        public Access(String state, String person, List<Account> accounts, Boolean guild_chat, Relay relay, String until, String link) {
            this(state, person, accounts, guild_chat, relay, until, link, null);
        }
        public Access { if (accounts != null) accounts = List.copyOf(accounts); }
        public String owner(String previous) {
            if ("unlinked".equals(state)) return null;
            return person == null && "none".equals(state) ? previous : person;
        }
        public boolean guest() { return "guest".equals(state); }
        public boolean admitted() { return "member".equals(state) || guest(); }
        public Relay grant() { return "member".equals(state) ? relay : null; }
    }
    public record Role(String label, List<Integer> colors) {
        public Role { colors = colors == null ? List.of() : List.copyOf(colors); }
    }
    public record Person(String id, String name, List<Account> accounts, Role role, Integer level, Map<String, String> look, boolean guest) {
        public Person { accounts = accounts == null ? List.of() : List.copyOf(accounts); look = look == null ? Map.of() : Map.copyOf(look); }
    }
    public record People(Boolean full, List<Person> set, List<String> remove) implements Wire.News {
        public People { if (set != null) set = List.copyOf(set); if (remove != null) remove = List.copyOf(remove); }
    }
    public record Card(String id, String icon, String text, long done, long goal, Boolean paid) {
        public boolean complete() { return Boolean.TRUE.equals(paid); }
    }
    public record Way(String text, long done, long goal) {}
    public record Quest(String id, String kind, String icon, String text, long done, long goal, Way other, Integer people, String ends_at, String state, Integer coins, String note, Boolean can_swap) {
        public Quest(String id, String kind, String icon, String text, long done, long goal, Way other, Integer people, String ends_at, String state, Integer coins, String note) {
            this(id, kind, icon, text, done, goal, other, people, ends_at, state, coins, note, null);
        }
        public boolean paid() { return "paid".equals(state); }
        public boolean complete() { return paid() || "finished".equals(state); }
        public boolean open() { return "open".equals(state); }
    }
    public record Me(Integer level, Long xp, Long from, Long to, Long coins, Integer pay, Integer waiting, List<Card> cards, List<Quest> quests, Map<String, String> look) implements Wire.News {
        public Me(Integer level, Long xp, Long from, Long to, Long coins, Integer pay, Integer waiting, List<Card> cards, Map<String, String> look) { this(level, xp, from, to, coins, pay, waiting, cards, null, look); }
        public Me { if (cards != null) cards = List.copyOf(cards); if (quests != null) quests = List.copyOf(quests); look = look == null ? Map.of() : Map.copyOf(look); }
    }
    public record Moment(String kind, Integer level, String text, Integer coins, String event, String starts_at, String from, String item,
                         String id, String icon, Long by, Long done, Long goal, Boolean guild, Boolean preview) implements Wire.News {
        public Moment(String kind, Integer level, String text, Integer coins, String event, String starts_at, String from, String item) {
            this(kind, level, text, coins, event, starts_at, from, item, null, null, null, null, null, null, null);
        }
    }
    public record Snapshot(Access access, Map<String, Person> people, Me me, long after) {
        public Snapshot { people = Map.copyOf(people); }
        public Person self() { return access == null || access.person == null ? null : people.get(access.person); }
        public Person named(String name) {
            Person found = null;
            for (Person person : people.values()) for (Account account : person.accounts) if (account.name.equalsIgnoreCase(name)) {
                if (found != null && found != person) return null;
                found = person;
            }
            return found;
        }
    }

    private static final Snapshot EMPTY = new Snapshot(null, Map.of(), null, 0);
    private static volatile Snapshot current = EMPTY;
    private static final List<Consumer<Snapshot>> listeners = new CopyOnWriteArrayList<>();
    private static final List<Consumer<Wire.News>> events = new CopyOnWriteArrayList<>();

    private Model() {}

    public static Snapshot current() { return current; }

    public static AutoCloseable listen(Consumer<Snapshot> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    public static AutoCloseable events(Consumer<Wire.News> listener) {
        events.add(listener);
        return () -> events.remove(listener);
    }

    private static <T> void publish(List<Consumer<T>> targets, T value) {
        for (var target : targets) {
            try { target.accept(value); }
            catch (RuntimeException failed) { targets.remove(target); }
        }
    }

    public static void reset() { publish(listeners, current = EMPTY); }

    public static boolean accept(Wire.News news) {
        Snapshot old = current;
        Snapshot next = switch (news) {
            case Access access -> {
                boolean keep = access.admitted() && old.access != null && access.state.equals(old.access.state)
                    && java.util.Objects.equals(access.person, old.access.person);
                boolean keepPeople = keep && (!access.guest() || java.util.Objects.equals(access.guild_chat, old.access.guild_chat));
                yield new Snapshot(access, keepPeople ? old.people : Map.of(), keep ? old.me : null, old.after);
            }
            case People delta -> {
                var people = new HashMap<>(Boolean.TRUE.equals(delta.full) ? Map.<String, Person>of() : old.people);
                if (delta.set != null) for (Person person : delta.set) people.put(person.id, person);
                if (delta.remove != null) delta.remove.forEach(people::remove);
                yield new Snapshot(old.access, people, old.me, old.after);
            }
            case Me me -> new Snapshot(old.access, old.people, me, old.after);
            case Wire.Chat chat -> new Snapshot(old.access, old.people, old.me, chat.seq());
            default -> old;
        };
        if (news instanceof Wire.Chat && next.after <= old.after) return false;
        if (next != old) publish(listeners, current = next);
        publish(events, news);
        return true;
    }
}
