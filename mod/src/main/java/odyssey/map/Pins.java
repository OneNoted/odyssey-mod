package odyssey.map;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import odyssey.settings.Saver;
import odyssey.settings.Shared;

public final class Pins {
    public record Pin(String name, int x, int y, int z, int color) {}

    private static volatile List<Pin> pins = List.of();
    private static volatile Consumer<String> problems = text -> {};
    private static Path file;
    private static Shared shared;
    private static int pending;

    private Pins() {}

    public static List<Pin> all() { return pins; }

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
        refresh();
    }

    public static void add(Pin pin) { change(all -> { if (!all.contains(pin)) all.add(pin); }); }
    public static void remove(Pin pin) { change(all -> all.remove(pin)); }

    private static synchronized void change(Consumer<List<Pin>> step) {
        List<Pin> next = new ArrayList<>(pins);
        step.accept(next);
        pins = List.copyOf(next);
        queue(step);
    }

    static synchronized void refresh() { queue(all -> {}); }

    private static void queue(Consumer<List<Pin>> step) {
        pending++;
        Worker.run(() -> {
            List<Pin> all = save(step);
            synchronized (Pins.class) {
                if (--pending == 0 && all != null && !all.equals(pins)) pins = List.copyOf(all);
            }
        });
    }

    private static List<Pin> save(Consumer<List<Pin>> step) {
        if (file == null) return null;
        List<Pin> after = new ArrayList<>();
        try {
            shared.alone(() -> {
                List<Pin> before = read();
                after.addAll(before);
                step.accept(after);
                if (!after.equals(before)) Saver.write(file, out -> out.write(new Gson().toJson(after).getBytes(StandardCharsets.UTF_8)));
            });
            return after;
        } catch (IOException | RuntimeException failed) {
            problems.accept("Could not save your pins: " + failed.getMessage());
            return null;
        }
    }

    private static List<Pin> read() throws IOException {
        return Files.exists(file) ? List.of(new Gson().fromJson(Files.readString(file), Pin[].class)) : List.of();
    }
}
