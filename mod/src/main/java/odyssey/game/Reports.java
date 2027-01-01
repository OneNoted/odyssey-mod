package odyssey.game;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.resources.Identifier;
import odyssey.Brand;
import odyssey.net.Bridge;
import odyssey.platform.Client;
import odyssey.report.Evidence;
import odyssey.report.ReportView;
import odyssey.ui.Thing;

final class Reports implements ReportView.Desk {
    static final ClickEvent OPEN = new ClickEvent.Custom(Identifier.fromNamespaceAndPath(Brand.ID, "report"), Optional.empty());
    private static final Set<String> BUILT_IN = Set.of("minecraft", "java", "fabricloader", "mixinextras");
    private static final long DAY = 86_400_000;
    private static boolean offered;
    private final Map<String, Path> paths = new LinkedHashMap<>();

    static void open(String text) { Minecraft.getInstance().schedule(() -> Stage.main().open(new ReportView(new Reports(), text), Client.shown())); }

    static void offer() {
        if (offered) return;
        offered = true;
        Thread.startVirtualThread(() -> {
            Path crash = Evidence.crash(game()), seen = Mod.FOLDERS.crash();
            if (crash == null || System.currentTimeMillis() - Evidence.when(crash) > DAY) return;
            String name = crash.getFileName().toString();
            try {
                if (Files.exists(seen) && Files.readString(seen).equals(name)) return;
                Files.createDirectories(seen.getParent());
                Files.writeString(seen, name);
            } catch (IOException unwritable) { return; }
            Minecraft.getInstance().execute(() -> { if (Minecraft.getInstance().player != null) Note.TROUBLE.say("The game crashed last time.", "Report it", OPEN); });
        });
    }

    private static Path game() { return FabricLoader.getInstance().getGameDir(); }

    @Override
    public List<ReportView.File> files() {
        List<ReportView.File> out = new ArrayList<>();
        Path log = game().resolve("logs/latest.log"), crash = Evidence.crash(game());
        if (Files.isRegularFile(log)) add(out, "latest.log", log, "Game log", size(log), Thing.SCROLL);
        if (crash != null && System.currentTimeMillis() - Evidence.when(crash) < 7 * DAY)
            add(out, "crash-report.txt", crash, "Crash report", DateTimeFormatter.ofPattern("d MMMM, HH:mm", Locale.ENGLISH).format(Instant.ofEpochMilli(Evidence.when(crash)).atZone(ZoneId.systemDefault())), Thing.CAMP);
        return out;
    }

    private void add(List<ReportView.File> out, String name, Path path, String label, String about, Thing thing) {
        paths.put(name, path);
        out.add(new ReportView.File(name, label, about, thing));
    }

    private static String size(Path file) {
        long bytes = file.toFile().length();
        return bytes < 1_000_000 ? Math.max(1, bytes / 1000) + " KB" : "%.1f MB".formatted(bytes / 1e6);
    }

    @Override
    public boolean live() {
        Bridge bridge = Chat.connection();
        return bridge != null && bridge.signed();
    }

    @Override
    public void send(String text, Set<String> names, Consumer<String> answer) {
        Bridge bridge = Chat.connection();
        if (bridge == null) {
            answer.accept("Not connected");
            return;
        }
        Map<String, String> about = new LinkedHashMap<>();
        about.put("text", text);
        about.put("name", Minecraft.getInstance().getUser().getName());
        about.put("mod", Brand.VERSION);
        about.put("minecraft", FabricLoader.getInstance().getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString());
        about.put("system", System.getProperty("os.name") + " " + System.getProperty("os.version") + ", Java " + Runtime.version().feature() + ", " + Runtime.getRuntime().maxMemory() / (1 << 20) + " MB");
        about.put("mods", FabricLoader.getInstance().getAllMods().stream().filter(mod -> mod.getContainingMod().isEmpty() && !BUILT_IN.contains(mod.getMetadata().getId()))
            .map(mod -> mod.getMetadata().getName()).sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", ")));
        bridge.report(about, () -> {
            Map<String, byte[]> files = new LinkedHashMap<>();
            for (var path : paths.entrySet()) if (names.contains(path.getKey())) files.put(path.getKey(), Evidence.read(path.getValue(), System.getProperty("user.home")));
            return files;
        }, code -> answer.accept(switch (code) {
            case "" -> null;
            case "rate_limited" -> "You’ve sent a few already. Try again in an hour.";
            case "reports_off" -> "Nobody has set up bug reports yet.";
            default -> "Couldn’t send it. Try again.";
        }));
    }

    @Override
    public void close() { Stage.main().ui().key(odyssey.ui.Key.ESCAPE, false, false); }
}
