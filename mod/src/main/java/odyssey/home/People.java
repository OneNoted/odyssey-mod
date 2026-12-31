package odyssey.home;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import odyssey.net.Model.Account;
import odyssey.net.Model.Person;
import odyssey.net.Model.Snapshot;

public final class People {
    public record One(Person person, String world, boolean near, boolean online) {
        public String account() { return main(person); }
    }

    private static final Comparator<One> CLOSE = Comparator.comparing((One one) -> !one.near).thenComparing(one -> !one.online());

    private People() {}

    public static List<One> around(Snapshot data) {
        boolean worlds = data.access() == null || !data.access().guest();
        Set<String> mine = new HashSet<>();
        if (data.self() != null) for (Account account : data.self().accounts()) if (account.world() != null) mine.add(account.world());
        List<One> all = new ArrayList<>();
        Map<String, Integer> crowds = new HashMap<>();
        for (Person person : data.people().values()) {
            if (person == data.self()) continue;
            One one = worlds ? one(person, mine) : new One(person, null, false, person.accounts().stream().anyMatch(People::here));
            if (one.world != null) crowds.merge(one.world, 1, Integer::sum);
            all.add(one);
        }
        all.sort(CLOSE.thenComparing(one -> -crowds.getOrDefault(one.world, 0)).thenComparing(one -> one.world != null ? one.world : "")
            .thenComparing(one -> one.person.name(), String.CASE_INSENSITIVE_ORDER).thenComparing(one -> one.person.id()));
        return all;
    }

    private static One one(Person person, Set<String> mine) {
        String world = null;
        for (Account account : person.accounts()) if (account.world() != null && (world == null || mine.contains(account.world()))) world = account.world();
        return new One(person, world, world != null && mine.contains(world), world != null);
    }

    static boolean here(Account account) { return Boolean.TRUE.equals(account.online()); }

    public static boolean told(Snapshot data) { return data.people().values().stream().anyMatch(person -> person.accounts().stream().anyMatch(account -> account.online() != null)); }

    public static List<One> matching(List<One> all, String find) {
        String[] words = find.strip().toLowerCase(Locale.ROOT).split("\\s+");
        return words[0].isEmpty() ? all : all.stream().filter(one -> {
            String told = told(one);
            for (String word : words) if (!told.contains(word)) return false;
            return true;
        }).toList();
    }

    private static String told(One one) {
        StringBuilder out = new StringBuilder(one.person.name());
        for (Account account : one.person.accounts()) {
            out.append('\n').append(account.name());
            if (account.world() != null) out.append('\n').append(account.world());
        }
        out.append('\n').append(role(one.person));
        if (one.person.guest()) out.append("\nguest");
        return out.toString().toLowerCase(Locale.ROOT);
    }

    static String role(Person person) { return person.role() == null || person.role().label() == null ? "" : person.role().label(); }

    public static String main(Person person) {
        for (Account account : person.accounts()) if (account.world() != null || here(account)) return account.uuid();
        return person.accounts().isEmpty() ? null : person.accounts().getFirst().uuid();
    }
}
