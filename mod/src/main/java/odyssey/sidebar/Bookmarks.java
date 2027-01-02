package odyssey.sidebar;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Catalogue.Kind;
import odyssey.settings.Saver;
import odyssey.settings.Shared;

public final class Bookmarks {
    private record Pin(String key, int id) {}

    private static final int MOST = 60;
    private final ExecutorService disk = Executors.newSingleThreadExecutor(work -> Thread.ofPlatform().daemon().name("bookmarks").unstarted(work));
    private final Path file;
    private final Consumer<String> problems;
    private final List<Consumer<List<String>>> pending = new ArrayList<>();
    private final List<Pin> pins = new ArrayList<>();
    private volatile List<String> read;
    private Catalogue known;
    private final Shared shared;

    public Bookmarks() { this(null, problem -> {}); }

    public Bookmarks(Path file, Consumer<String> problems) {
        this.file = file;
        shared = file == null ? null : new Shared(file.resolveSibling("bookmarks.lock"));
        this.problems = problems;
        if (file != null) disk.execute(this::load);
    }

    private List<String> stored() throws IOException {
        return Files.exists(file) ? Files.readAllLines(file).stream().filter(line -> !line.isBlank()).distinct().limit(MOST).toList() : List.of();
    }

    private void load() {
        try {
            read = stored();
        } catch (IOException broken) {
            problems.accept("Could not read your bookmarks: " + broken.getMessage());
        }
    }

    boolean arrived() { return read != null; }

    static String key(Catalogue all, int id) {
        String name = all.kind(id) + "/" + all.name(id);
        return all.kind(id) == Kind.RECIPE ? name + "/" + Integer.toHexString(all.details(id).needs().hashCode()) : name;
    }

    private void merge() {
        if (read == null) return;
        for (String key : read) if (!has(key)) pins.add(new Pin(key, -1));
        read = null;
        known = null;
    }

    private boolean has(String key) { return pins.stream().anyMatch(pin -> pin.key.equals(key)); }

    public boolean has(Catalogue all, int id) {
        merge();
        return has(key(all, id));
    }

    int[] ids(Catalogue all) {
        merge();
        if (all != known) resolve(all);
        return pins.stream().mapToInt(Pin::id).filter(id -> id >= 0).toArray();
    }

    private void resolve(Catalogue all) {
        known = all;
        Map<String, Integer> found = new HashMap<>();
        for (Pin pin : pins) found.put(pin.key, -1);
        for (int id = 0; id < all.size() && !pins.isEmpty(); id++) found.replace(key(all, id), -1, id);
        pins.replaceAll(pin -> new Pin(pin.key, found.get(pin.key)));
        pins.sort(Comparator.comparing(pin -> pin.id < 0));
    }

    public void toggle(Catalogue all, int id) {
        ids(all);
        String key = key(all, id);
        if (pins.removeIf(pin -> pin.key.equals(key))) save(lines -> lines.remove(key));
        else if (pins.size() < MOST) {
            pins.add(ids(all).length, new Pin(key, id));
            save(lines -> { if (!lines.contains(key) && lines.size() < MOST) lines.add(key); });
        }
    }

    void move(int from, int to) { pins.add(to, pins.remove(from)); }

    void changed() {
        List<String> order = pins.stream().map(Pin::key).toList();
        save(lines -> lines.sort(Comparator.comparingInt(key -> order.contains(key) ? order.indexOf(key) : MOST)));
    }

    private void save(Consumer<List<String>> change) {
        if (file == null) return;
        disk.execute(() -> {
            pending.add(change);
            try {
                shared.alone(() -> {
                    var lines = new ArrayList<>(stored());
                    pending.forEach(edit -> edit.accept(lines));
                    Saver.write(file, out -> out.write(String.join("\n", lines).getBytes(StandardCharsets.UTF_8)));
                    pending.clear();
                });
            } catch (IOException failed) {
                problems.accept("Could not save your bookmarks: " + failed.getMessage());
            }
        });
    }

    public void flush() {
        disk.shutdown();
        try {
            if (!disk.awaitTermination(2, TimeUnit.SECONDS)) problems.accept("Your last bookmark may not be saved.");
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }
}
