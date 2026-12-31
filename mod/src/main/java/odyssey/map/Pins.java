package odyssey.map;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import odyssey.settings.Saver;
import odyssey.settings.Shared;

public final class Pins {
    public record Pin(String name, int x, int y, int z, int color) {}

    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
    private static volatile List<Pin> pins = List.of();
    private static volatile Consumer<String> problems = text -> {};
    private static Path file;
    private static Shared shared;
    private static int pending;

    private Pins() {}

    public static List<Pin> all() { return pins; }
    public static void listen(Runnable changed) { LISTENERS.add(changed); }

    public static void start(Path path, Consumer<String> report) {
        problems = report;
        Worker.run(() -> {
            try {
                shared = new Shared(path.resolveSibling("pins.lock"));
                file = path;
                shared.alone(Pins::read);
            } catch (IOException | RuntimeException broken) {
                file = null;
                report.accept("Could not read your pins: " + broken.getMessage());
            }
        });
        List<Pin> early = pins;
        synchronized (Pins.class) {
            queue(all -> { for (Pin pin : early) if (!all.contains(pin)) all.add(pin); });
        }
    }

    public static synchronized void add(Pin pin) {
        if (pins.contains(pin)) return;
        List<Pin> next = new ArrayList<>(pins);
        next.add(pin);
        change(next, all -> { if (!all.contains(pin)) all.add(pin); });
    }

    public static synchronized void remove(Pin pin) {
        List<Pin> next = new ArrayList<>(pins);
        if (next.remove(pin)) change(next, all -> all.remove(pin));
    }

    static synchronized void refresh() { queue(all -> {}); }

    private static void queue(Consumer<List<Pin>> step) {
        pending++;
        Worker.run(() -> {
            List<Pin> all = save(step);
            boolean changed;
            synchronized (Pins.class) {
                changed = --pending == 0 && all != null && !all.equals(pins);
                if (changed) pins = List.copyOf(all);
            }
            if (changed) LISTENERS.forEach(Runnable::run);
        });
    }

    private static void change(List<Pin> next, Consumer<List<Pin>> step) {
        pins = List.copyOf(next);
        LISTENERS.forEach(Runnable::run);
        queue(step);
    }

    private static List<Pin> save(Consumer<List<Pin>> step) {
        if (file == null) return null;
        List<Pin> after = new ArrayList<>();
        try {
            shared.alone(() -> {
                List<Pin> before = read();
                after.addAll(before);
                step.accept(after);
                if (!after.equals(before)) write(after);
            });
            return after;
        } catch (IOException | RuntimeException failed) {
            problems.accept("Could not save your pins: " + failed.getMessage());
            return null;
        }
    }

    private static List<Pin> read() throws IOException { return Files.exists(file) ? List.of(new Gson().fromJson(Files.readString(file), Pin[].class)) : List.of(); }

    private static void write(List<Pin> all) throws IOException { Saver.write(file, out -> out.write(new Gson().toJson(all).getBytes(StandardCharsets.UTF_8))); }
}
