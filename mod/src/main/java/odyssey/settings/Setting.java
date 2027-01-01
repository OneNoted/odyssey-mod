package odyssey.settings;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

public final class Setting<T> {
    public sealed interface Kind<T> permits Toggle, Range, Choice, Kept {
        T read(String raw);

        List<String> options();
    }

    public record Toggle() implements Kind<Boolean> {
        @Override
        public Boolean read(String raw) {
            return switch (raw.toLowerCase(Locale.ROOT)) {
                case "on", "true" -> true;
                case "off", "false" -> false;
                default -> throw new IllegalArgumentException("It's either on or off");
            };
        }

        @Override
        public List<String> options() { return List.of("on", "off"); }
    }

    public record Range(int min, int max, int step, String unit) implements Kind<Integer> {
        @Override
        public Integer read(String raw) {
            try {
                int value = Integer.parseInt(raw.endsWith(unit) ? raw.substring(0, raw.length() - unit.length()) : raw);
                if (value >= min && value <= max) return value;
            } catch (NumberFormatException wrong) {
                throw new IllegalArgumentException("That has to be a whole number from %d to %d".formatted(min, max), wrong);
            }
            throw new IllegalArgumentException("That has to be a whole number from %d to %d".formatted(min, max));
        }

        @Override
        public List<String> options() { return List.of(); }
    }

    public record Choice(List<String> options) implements Kind<String> {
        @Override
        public String read(String raw) {
            for (String option : options) if (option.equalsIgnoreCase(raw)) return option;
            throw new IllegalArgumentException("Pick one of these: " + String.join(", ", options));
        }
    }

    record Kept(String shape) implements Kind<String> {
        @Override
        public String read(String raw) {
            if (raw.matches(shape)) return raw;
            throw new IllegalArgumentException("That doesn't work here");
        }

        @Override
        public List<String> options() { return List.of(); }
    }

    public final String key, group, label;
    String help = "";
    public final Kind<T> kind;
    public final T fallback;
    private volatile T value;
    private Supplier<String> lock = () -> null;
    private T forced;

    Setting(String key, String group, String label, Kind<T> kind, T fallback) {
        this.key = key;
        this.group = group;
        this.label = label;
        this.kind = kind;
        this.fallback = kind.read(String.valueOf(fallback));
        value = this.fallback;
    }

    Setting<T> help(String line) { help = line; return this; }
    Setting<T> lock(Supplier<String> reason, T forced) {
        lock = reason;
        this.forced = forced;
        return this;
    }

    public String locked() { return lock.get(); }
    public T get() { return locked() == null ? value : forced; }
    public boolean changed() { return !value.equals(fallback); }
    String stored() { return String.valueOf(value); }
    void load(String raw) { value = kind.read(raw); }

    public void set(T next) {
        if (next.equals(value)) return;
        value = kind.read(String.valueOf(next));
        Settings.save(this);
    }

    public void write(String raw) { set(kind.read(raw)); }

    public String shown() {
        T now = get();
        return now instanceof Boolean on ? on ? "on" : "off" : kind instanceof Range range ? now + range.unit() : String.valueOf(now);
    }
}
