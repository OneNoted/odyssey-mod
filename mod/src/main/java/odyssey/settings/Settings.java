package odyssey.settings;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.Predicate;
import odyssey.Brand;

public final class Settings {
    private static final Map<String, Setting<?>> ALL = new LinkedHashMap<>();
    private static final ExecutorService DISK = Executors.newSingleThreadExecutor(work -> Thread.ofPlatform().daemon().name("settings").unstarted(work));
    private static Predicate<String> installed = mod -> false;
    private static Consumer<String> report = problem -> {};
    private static Changes changes;

    public static final Setting<Boolean> BRIDGE = toggle("chat.bridge", "Chat", "Guild chat", true);
    public static final Setting<Boolean> VISIBLE = toggle("chat.visible", "Chat", "Show messages", true);
    public static final Setting<Boolean> EVENTS = toggle("chat.events", "Chat", "Guild events", true).help("Sends joins, rank changes and bank stuff to Discord");
    public static final Setting<Boolean> COMPLETE = toggle("chat.complete", "Chat", "Suggestions", true);
    public static final Setting<Boolean> PICTURES = toggle("chat.pictures", "Chat", "Pictures", true);
    public static final Setting<Boolean> EMOJI = toggle("chat.emoji", "Chat", "Emoji", true);
    public static final Setting<Boolean> ITEMS = toggle("chat.items", "Chat", "Item pictures", true).help("Draws items people share so Discord can show them");
    public static final Setting<Boolean> CHANNEL_SOUND = toggle("chat.sound", "Chat", "Channel sound", true);
    public static final Setting<Boolean> NAME_PING = toggle("ping.name", "Pings", "My name", true)
        .lock(() -> installed.test("wynntils") ? "Wynntils already plays a sound" : null, false);
    public static final Setting<Boolean> ROLE_PING = toggle("ping.roles", "Pings", "Roles", true);
    public static final Setting<String> PING_SOUND = choice("ping.sound", "Pings", "Sound", "Two bells", "One bell", "Chime");
    public static final Setting<Integer> PING_VOLUME = range("ping.volume", "Pings", "Volume", 60, 0, 100, 5, "%");
    public static final Setting<Boolean> QUIET_HOURS = toggle("ping.quiet", "Pings", "Quiet hours", false).help("23:00 to 08:00");
    public static final Setting<Boolean> HUD = toggle("hud.on", "HUD", "HUD", true);
    public static final Setting<String> HUD_REACH = choice("hud.reach", "HUD", "Compass reach", "Any", "5 km", "1 km");
    public static final Setting<Boolean> HUD_DONE = toggle("hud.done", "HUD", "Finished materials", true);
    public static final Setting<Boolean> HUD_QUESTS = toggle("hud.quests", "HUD", "All quests", false);
    public static final Setting<Boolean> HUD_COORDINATES = toggle("hud.coordinates", "HUD", "Coordinates", true);
    public static final Setting<String> HUD_BACK = choice("hud.back", "HUD", "Background", "None", "Light", "Dark");
    public static final Setting<String> HUD_NOTICES = choice("hud.notices", "HUD", "Notices stay", "5 seconds", "3 seconds", "10 seconds");
    public static final Setting<Boolean> LOOKUP = toggle("lookup.on", "World", "Item lookup", true);
    public static final Setting<Boolean> HOME = toggle("home.on", "World", "Home", true);
    public static final Setting<Boolean> SIDEBAR = toggle("items.sidebar", "Items", "Item list", true);
    public static final Setting<String> SIDE = choice("items.side", "Items", "Side", "Right", "Left");
    public static final Setting<Integer> COLUMNS = range("items.columns", "Items", "Most columns", 12, 3, 12, 1, "");
    public static final Setting<Integer> ROWS = range("items.rows", "Items", "Most rows", 100, 5, 100, 5, "");
    public static final Setting<Boolean> LIGHT = toggle("items.light", "Items", "Highlight matches", true);
    public static final Setting<Boolean> SHOP = toggle("shop.on", "Looks", "Shop", true);
    public static final Setting<Boolean> HEADS = toggle("look.heads", "Looks", "Player heads", true);
    public static final Setting<Boolean> MAP = toggle("map.on", "World", "World map", true);
    public static final Setting<Boolean> MAP_LAND = toggle("map.land", "World", "Show the land", true).help("Pictures by Wynntils (9 MB)");
    public static final Setting<String> MAP_LIST = add(new Setting<>("map.list", "", "", new Setting.Kept("(open|shut)(,[a-z]{1,20}){0,20}"), "shut,gathering"));
    public static final Setting<Boolean> SKY = toggle("look.sky", "Looks", "Night sky", true);
    public static final Setting<Boolean> SKY_SOUND = toggle("look.chimes", "Looks", "Sky sounds", true);
    public static final Setting<Boolean> COMET = toggle("look.comet", "Looks", "Comets in pop-ups", true);
    public static final Setting<Boolean> POPUPS = toggle("look.popups", "Looks", "Small pop-ups", true);
    public static final Setting<Boolean> POPUP_SOUND = toggle("look.pops", "Looks", "Pop-up sounds", true);
    public static final Setting<Boolean> MOTION = toggle("look.motion", "Looks", "Motion", true);
    public static final Setting<Boolean> NAME_MOTION = toggle("look.names", "Looks", "Name motion", true);
    public static final Setting<Boolean> ROLE_COLORS = toggle("look.roles", "Looks", "Role colours", true);
    public static final Setting<String> UPDATES = choice("mod.updates", "Updates", "Install updates", "When I quit", "Ask first", "Off");

    private Settings() {}

    private static Setting<Boolean> toggle(String key, String group, String label, boolean fallback) {
        return add(new Setting<>(key, group, label, new Setting.Toggle(), fallback));
    }

    private static Setting<Integer> range(String key, String group, String label, int fallback, int min, int max, int step, String unit) {
        return add(new Setting<>(key, group, label, new Setting.Range(min, max, step, unit), fallback));
    }

    private static Setting<String> choice(String key, String group, String label, String... options) {
        return add(new Setting<>(key, group, label, new Setting.Choice(List.of(options)), options[0]));
    }

    private static <T> Setting<T> add(Setting<T> setting) {
        if (ALL.put(setting.key, setting) != null) throw new IllegalStateException("Two settings use the key " + setting.key);
        return setting;
    }

    public static List<Setting<?>> all() { return ALL.values().stream().filter(setting -> !setting.group.isEmpty()).toList(); }
    public static Setting<?> find(String key) { return ALL.get(key); }

    public static void load(Path path, Predicate<String> mods, Consumer<String> problems) {
        changes = new Changes(path);
        installed = mods;
        report = problems;
        if (!Files.exists(path)) {
            if (path.getFileName().toString().equals(Brand.ID + ".json")) {
                carry(path.resolveSibling(Brand.ID).resolve("config.json"));
                changes.first();
            }
            return;
        }
        try {
            for (Map.Entry<String, JsonElement> entry : JsonParser.parseString(Files.readString(path)).getAsJsonObject().entrySet()) {
                Setting<?> setting = ALL.get(entry.getKey());
                if (setting != null) read(setting, entry.getValue());
            }
        } catch (IOException | RuntimeException broken) {
            Path aside = path.resolveSibling(path.getFileName() + ".broken");
            report.accept("Could not read %s, so the defaults are used. Your file is kept as %s. (%s)".formatted(path, aside, broken.getMessage()));
            try {
                Files.move(path, aside, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException stuck) {
                report.accept("Could not move it aside: " + stuck.getMessage());
            }
        }
    }

    private static void carry(Path old) {
        try {
            if (!Files.isRegularFile(old) || Files.size(old) > 16384) return;
            var values = new LinkedHashMap<String, Boolean>();
            try (var reader = new JsonReader(Files.newBufferedReader(old))) {
                reader.setStrictness(Strictness.STRICT);
                reader.beginObject();
                while (reader.hasNext()) {
                    String key = reader.nextName();
                    if (reader.peek() == JsonToken.BOOLEAN) values.put(key, reader.nextBoolean());
                    else reader.skipValue();
                }
                reader.endObject();
                if (reader.peek() != JsonToken.END_DOCUMENT) return;
            }
            if (Boolean.FALSE.equals(values.get("autoConnect"))) BRIDGE.load("off");
            if (Boolean.FALSE.equals(values.get("bridgeVisible"))) VISIBLE.load("off");
            if (Boolean.FALSE.equals(values.get("discordRankOverrides"))) ROLE_COLORS.load("off");
            if (Boolean.FALSE.equals(values.get("animatedRoleColors"))) NAME_MOTION.load("off");
            if (Boolean.FALSE.equals(values.get("checkUpdates"))) UPDATES.load("Off");
            else if (Boolean.FALSE.equals(values.get("autoUpdate"))) UPDATES.load("Ask first");
        } catch (IOException | RuntimeException ignored) {}
    }

    private static void read(Setting<?> setting, JsonElement value) {
        try {
            setting.load(value.getAsString());
        } catch (RuntimeException wrong) {
            report.accept("%s in the settings file is not valid, so it stays %s. %s".formatted(setting.key, setting.shown(), wrong.getMessage()));
        }
    }

    static void save(Setting<?> setting) {
        if (changes != null) changes.add(setting);
    }

    private static final class Changes {
        private final Path file;
        private final Map<String, String> pending = new LinkedHashMap<>();
        private final Shared shared;

        private final Map<String, String> edits = new LinkedHashMap<>();

        Changes(Path file) {
            this.file = file;
            shared = new Shared(file.resolveSibling(file.getFileName() + ".lock"));
        }

        void first() {
            JsonObject initial = new JsonObject();
            for (Setting<?> setting : ALL.values()) if (setting.changed()) initial.addProperty(setting.key, setting.stored());
            DISK.execute(() -> write(initial));
        }

        synchronized void add(Setting<?> setting) {
            boolean start = pending.isEmpty();
            pending.put(setting.key, setting.changed() ? setting.stored() : null);
            if (start) DISK.execute(() -> write(null));
        }

        private synchronized void collect() {
            edits.putAll(pending);
            pending.clear();
        }

        private void write(JsonObject initial) {
            if (initial == null) collect();
            try {
                shared.alone(() -> {
                    if (initial != null && Files.exists(file)) return;
                    JsonObject out = initial != null ? initial : Files.exists(file)
                        ? JsonParser.parseString(Files.readString(file)).getAsJsonObject() : new JsonObject();
                    edits.forEach((key, value) -> {
                        if (value == null) out.remove(key);
                        else out.addProperty(key, value);
                    });
                    String text = new GsonBuilder().setPrettyPrinting().create().toJson(out) + "\n";
                    Saver.write(file, stream -> stream.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                });
                edits.clear();
            } catch (IOException | RuntimeException failed) {
                if (initial != null) initial.asMap().forEach((key, value) -> edits.putIfAbsent(key, value.getAsString()));
                report.accept("Could not save your settings: " + failed.getMessage());
            }
        }
    }

    public static void flush() {
        try {
            DISK.submit(() -> {}).get(2, TimeUnit.SECONDS);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException slow) {
            report.accept("Your last change may not be saved.");
        }
    }
}
