package odyssey.hud;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import odyssey.settings.Saver;
import odyssey.settings.Shared;

public final class Keeper {
    record Loaded(int slot, List<Layout> layouts, List<Goals.Goal> goals, List<String> quests) {}
    record Saved(int slot, List<String> layouts, List<Goals.Goal> goals, List<String> quests) {}

    private final Path file;
    private final Shared shared;
    private Saved previous;
    private final Consumer<String> problems;
    private CompletableFuture<Void> disk = CompletableFuture.completedFuture(null);

    public Keeper(Path file, Consumer<String> problems) {
        this.file = file;
        shared = new Shared(file.resolveSibling("hud.lock"));
        this.problems = problems;
    }

    void read(History.State start, Consumer<Loaded> then) {
        disk = disk.thenRunAsync(() -> {
            Saved saved = new Saved(0, List.of(), List.of(), List.of());
            if (Files.exists(file)) try {
                saved = parse(Files.readAllLines(file));
            } catch (IOException | RuntimeException broken) {
                Path aside = file.resolveSibling(file.getFileName() + ".broken");
                problems.accept("Could not read your HUD, so it starts fresh. Your file is kept as " + aside + ". (" + broken.getMessage() + ")");
                aside(aside);
            }
            var layouts = new ArrayList<>(start.layouts());
            for (int i = 0; i < Math.min(layouts.size(), saved.layouts().size()); i++) {
                Layout layout = Layout.read(saved.layouts().get(i), layouts.get(i));
                if (layout != null) layouts.set(i, layout);
            }
            previous = snapshot(new History.State(saved.slot(), layouts), saved.goals(), saved.quests());
            then.accept(new Loaded(saved.slot(), layouts, saved.goals(), saved.quests()));
        });
    }

    private void aside(Path to) {
        try {
            Files.move(file, to, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException stuck) {
            problems.accept("Could not move it aside: " + stuck.getMessage());
        }
    }

    static Saved parse(List<String> lines) {
        int slot = 0;
        List<String> quests = List.of();
        List<String> layouts = new ArrayList<>();
        List<Goals.Goal> goals = new ArrayList<>();
        for (String line : lines) {
            String[] parts = line.split("\t");
            switch (parts[0]) {
                case "slot" -> slot = Math.clamp(Integer.parseInt(parts[1]), 0, Hud.SLOTS - 1);
                case "quest" -> quests = List.of(parts).subList(1, parts.length);
                case "layout" -> layouts.add(parts[1]);
                case "goal" -> {
                    List<Goals.Need> needs = new ArrayList<>();
                    for (int i = 2; i + 1 < parts.length; i += 2) needs.add(new Goals.Need(parts[i + 1], Integer.parseInt(parts[i])));
                    goals.add(new Goals.Goal(parts[1], needs));
                }
                default -> {}
            }
        }
        return new Saved(slot, layouts, goals, quests);
    }

    static Saved snapshot(History.State state, List<Goals.Goal> goals, List<String> quests) {
        return new Saved(state.slot(), state.layouts().stream().map(Layout::text).toList(), goals, quests);
    }

    static List<String> lines(History.State state, List<Goals.Goal> goals) { return lines(snapshot(state, goals, List.of())); }

    private static List<String> lines(Saved state) {
        List<String> out = new ArrayList<>(List.of("slot\t" + state.slot()));
        for (String layout : state.layouts()) out.add("layout\t" + layout);
        if (!state.quests().isEmpty()) out.add("quest\t" + String.join("\t", state.quests()));
        for (Goals.Goal goal : state.goals()) {
            StringBuilder line = new StringBuilder("goal\t" + goal.name());
            for (Goals.Need need : goal.needs()) line.append('\t').append(need.count()).append('\t').append(need.name());
            out.add(line.toString());
        }
        return out;
    }

    private Saved merge(Saved next, Saved current) {
        var layouts = new ArrayList<>(next.layouts());
        for (int i = 0; i < Math.min(current.layouts().size(), layouts.size()); i++)
            if (layouts.get(i).equals(previous.layouts().get(i))) layouts.set(i, current.layouts().get(i));
        return new Saved(next.slot() == previous.slot() ? current.slot() : next.slot(), layouts,
            next.goals().equals(previous.goals()) ? current.goals() : next.goals(), next.quests().equals(previous.quests()) ? current.quests() : next.quests());
    }

    void write(Saved next) {
        disk = disk.thenRunAsync(() -> {
            try {
                shared.alone(() -> {
                    Saved merged = Files.exists(file) ? merge(next, parse(Files.readAllLines(file))) : next;
                    Saver.write(file, out -> out.write(String.join("\n", lines(merged)).getBytes(StandardCharsets.UTF_8)));
                    previous = next;
                });
            } catch (IOException | RuntimeException failed) {
                problems.accept("Could not save your HUD: " + failed.getMessage());
            }
        });
    }

    void flush() {
        try {
            disk.get(2, TimeUnit.SECONDS);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException slow) {
            problems.accept("Your last change to the HUD may not be saved.");
        }
    }
}
