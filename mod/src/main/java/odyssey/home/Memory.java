package odyssey.home;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import odyssey.net.Model.Access;
import odyssey.net.Model.Account;
import odyssey.net.Model.Me;
import odyssey.net.Model.People;
import odyssey.net.Model.Person;
import odyssey.net.Model.Snapshot;
import odyssey.net.Standing;
import odyssey.net.Wire;
import odyssey.settings.Saver;

public final class Memory {
    public record Past(Snapshot data, Instant at) {}

    private static final Duration KEPT = Duration.ofDays(7);
    private static final int CHUNK = 50;
    private final Path file;
    private final String player;
    private Snapshot live;
    private Instant seen;
    private Past past;
    private boolean decided;

    public Memory(Path file, String player) {
        this.file = file;
        this.player = player;
    }

    public synchronized void see(Snapshot data, Instant now) {
        if (data.access() == null) return;
        if (!data.access().admitted()) {
            past(now);
            live = null;
            return;
        }
        decided = true;
        live = data;
        past = null;
        seen = now;
    }

    public synchronized boolean told(Standing standing, Access access) {
        boolean sure = standing == Standing.NOT_LINKED || standing == Standing.NOT_INVITED && access != null && !access.admitted() && access.person() != null;
        if (!sure || decided && live == null && past == null) return false;
        forget();
        return true;
    }

    public synchronized Past past(Instant now) {
        if (past == null && live != null) past = new Past(old(live), seen);
        if (past != null && over(past, now)) forget();
        return past;
    }

    private void forget() {
        decided = true;
        live = null;
        past = null;
    }

    private static boolean over(Past past, Instant now) {
        if (past.at.plus(KEPT).isBefore(now)) return true;
        String until = past.data.access().until();
        try {
            return until != null && Instant.parse(until).isBefore(now);
        } catch (java.time.DateTimeException odd) {
            return true;
        }
    }

    private static Snapshot old(Snapshot data) {
        Access a = data.access();
        Map<String, Person> people = new HashMap<>();
        data.people().forEach((id, p) -> people.put(id, new Person(p.id(), p.name(), p.accounts().stream().map(one -> new Account(one.uuid(), one.name(), one.main(), null)).toList(), p.role(), p.level(), p.look(), p.guest())));
        return new Snapshot(new Access(a.state(), a.person(), a.accounts(), null, null, a.until(), null), people, data.me(), 0);
    }

    public synchronized void save(Instant now) throws IOException {
        Past keep = past(now);
        if (keep == null) {
            if (decided) Files.deleteIfExists(file);
            return;
        }
        JsonObject head = new JsonObject();
        head.addProperty("player", player);
        head.addProperty("at", keep.at.toString());
        List<String> lines = new ArrayList<>(List.of(head.toString(), keep.data.access().write()));
        List<Person> people = List.copyOf(keep.data.people().values());
        for (int i = 0; i < people.size(); i += CHUNK) lines.add(new People(null, people.subList(i, Math.min(people.size(), i + CHUNK)), null).write());
        if (keep.data.me() != null) lines.add(keep.data.me().write());
        Saver.write(file, out -> out.write(String.join("\n", lines).getBytes(StandardCharsets.UTF_8)));
    }

    public synchronized void load(Instant now) {
        if (decided) return;
        decided = true;
        try {
            if (!Files.exists(file)) return;
            List<String> lines = Files.readAllLines(file);
            JsonObject head = JsonParser.parseString(lines.getFirst()).getAsJsonObject();
            if (!player.equals(head.get("player").getAsString())) return;
            Access access = null;
            Me me = null;
            Map<String, Person> people = new HashMap<>();
            for (String line : lines.subList(1, lines.size())) switch (Wire.read(line, true)) {
                case Access one -> access = one;
                case Me one -> me = one;
                case People some -> some.set().forEach(person -> people.put(person.id(), person));
                case null, default -> {}
            }
            if (access == null || !access.admitted() || people.values().stream().anyMatch(person -> person.name() == null)) return;
            past = new Past(new Snapshot(access, people, me, 0), Instant.parse(head.get("at").getAsString()));
            past(now);
        } catch (IOException | RuntimeException unread) {
            past = null;
        }
    }
}
