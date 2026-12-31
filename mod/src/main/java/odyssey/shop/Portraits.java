package odyssey.shop;

import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;
import javax.imageio.ImageIO;
import odyssey.net.Download;
import odyssey.settings.Saver;
import odyssey.ui.Color;

public final class Portraits {
    public record Face(String account, int[] dots) {}
    private record Entry(String skin, int[] dots, long day) {}

    private static final int DOTS = Faces.PIXELS * Faces.PIXELS, BIGGEST = 1 << 16;
    private static final int DOWNLOADS = 2;
    private static final long WEEK = 7;
    private static final long AGAIN = 5_000_000_000L;
    private static final Duration PATIENCE = Duration.ofSeconds(5);
    private static final String HOST = "textures.minecraft.net";
    private final Path file, skins;
    private final String agent;
    private final Host host;
    private final Search search;
    private final Duration silence;
    private final Clock clock;
    private final ExecutorService net = Executors.newFixedThreadPool(DOWNLOADS, Thread.ofVirtual().factory());
    private final ExecutorService work = Executors.newSingleThreadExecutor(Thread.ofVirtual().factory());
    private final ConcurrentLinkedQueue<Face> ready = new ConcurrentLinkedQueue<>();
    private final Set<String> loading = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> asked = new HashMap<>();
    private Set<String> visible = new HashSet<>(), shown = Set.of();
    private boolean painted;
    private LinkedHashMap<String, Entry> book;
    private boolean changed;
    private final AtomicInteger waiting = new AtomicInteger();

    public interface Lookup { String textures(String account) throws Exception; }

    interface Host { InputStream open(String skin) throws IOException, InterruptedException; }

    public Portraits(Path file, Path skins, String agent, Lookup lookup) { this(file, skins, agent, null, PATIENCE, lookup, Clock.systemUTC(), Search.GAP, Search.PAUSE, System::nanoTime); }

    Portraits(Path file, Path skins, String agent, Host host, Duration silence, Lookup lookup, Clock clock, Duration gap, Duration pause, LongSupplier ticks) {
        this.clock = clock;
        search = new Search(lookup, gap, pause, ticks, (account, textures) -> load(account, skin(textures)));
        this.host = host == null ? this::download : host;
        this.silence = silence;
        this.file = file;
        this.skins = skins;
        this.agent = agent;
    }

    private static final class Web { static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(PATIENCE).build(); }

    public boolean due(String account, long now) {
        Long last = asked.get(account);
        return last == null || now - last >= AGAIN;
    }

    public void ask(String account, String textures, long now) {
        if (!due(account, now)) return;
        asked.put(account, now);
        work(() -> find(account, textures));
    }

    public void paint() {
        visible = new HashSet<>();
        painted = true;
    }

    public void show(String account) { visible.add(account); }

    public void seen() {
        if (painted) shown = Set.copyOf(visible);
        painted = false;
        seen(shown);
    }

    void seen(Set<String> visible) { search.seen(visible); }

    private void work(Runnable task) {
        waiting.incrementAndGet();
        work.execute(() -> {
            task.run();
            if (waiting.decrementAndGet() == 0 && changed) write();
        });
    }

    public void prepare() { work.execute(() -> { if (book == null) book = read(); }); }
    public Face next() { return ready.poll(); }

    private long today() { return clock.instant().getEpochSecond() / 86400; }

    private void find(String account, String textures) {
        if (book == null) book = read();
        Entry had = book.get(account);
        if (had != null) ready.add(new Face(account, had.dots));
        String skin = skin(textures);
        if (skin == null) {
            if (had == null || today() - had.day >= WEEK) search.want(account);
        } else if (had == null || !had.skin.equals(skin)) net.execute(() -> {
            try {
                load(account, skin);
            } catch (Exception unavailable) {
                Thread.interrupted();
            }
        });
        else if (had.day != today()) keep(account, skin, had.dots);
    }

    private void load(String account, String skin) throws Exception {
        if (skin == null || !loading.add(account)) return;
        try {
            int[] dots = face(ImageIO.read(new ByteArrayInputStream(bytes(skin))));
            work(() -> {
                keep(account, skin, dots);
                ready.add(new Face(account, dots));
            });
        } finally {
            work.execute(() -> loading.remove(account));
        }
    }

    private void keep(String account, String skin, int[] dots) {
        book.remove(account);
        book.put(account, new Entry(skin, dots, today()));
        if (book.size() > Faces.MOST * 2) book.pollFirstEntry();
        changed = true;
    }

    static String skin(String textures) {
        if (textures == null) return null;
        try {
            var root = JsonParser.parseString(new String(Base64.getDecoder().decode(textures), StandardCharsets.UTF_8)).getAsJsonObject();
            URI url = URI.create(root.getAsJsonObject("textures").getAsJsonObject("SKIN").get("url").getAsString());
            return HOST.equals(url.getHost()) && url.getPath().matches("/texture/[0-9a-f]{32,64}") ? url.getPath().substring(9) : null;
        } catch (RuntimeException unread) {
            return null;
        }
    }

    static String stored(String skin) throws GeneralSecurityException {
        String name = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(skin.getBytes(StandardCharsets.UTF_16LE)));
        return name.substring(0, 2) + "/" + name;
    }

    private byte[] bytes(String skin) throws Exception {
        Path held = skins == null ? null : skins.resolve(stored(skin));
        if (held != null && Files.isRegularFile(held) && Files.size(held) <= BIGGEST) return Files.readAllBytes(held);
        return read(host.open(skin));
    }

    private InputStream download(String skin) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://" + HOST + "/texture/" + skin)).timeout(PATIENCE).header("User-Agent", agent).build();
        HttpResponse<InputStream> answer = Web.HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (answer.statusCode() != 200) {
            answer.body().close();
            throw new IOException("No skin");
        }
        return answer.body();
    }

    private byte[] read(InputStream source) throws IOException {
        try (Download body = new Download(source, silence)) {
            byte[] data = body.readNBytes(BIGGEST + 1);
            if (data.length > BIGGEST) throw new IOException("No skin");
            return data;
        }
    }

    static int[] face(BufferedImage skin) throws IOException {
        if (skin == null || skin.getWidth() != 64 || skin.getHeight() < 32) throw new IOException("Not a skin");
        int[] dots = new int[DOTS];
        for (int i = 0; i < DOTS; i++) {
            int x = i % Faces.PIXELS, y = i / Faces.PIXELS, under = skin.getRGB(8 + x, 8 + y), hat = skin.getRGB(40 + x, 8 + y);
            dots[i] = 0xFF000000 | Color.mix(under, hat, (hat >>> 24) / 255.0) & 0xFFFFFF;
        }
        return dots;
    }

    private LinkedHashMap<String, Entry> read() {
        LinkedHashMap<String, Entry> out = new LinkedHashMap<>();
        try {
            if (Files.exists(file)) for (String line : Files.readAllLines(file)) {
                String[] parts = line.split(" ");
                if (parts.length < 3) continue;
                byte[] packed = Base64.getDecoder().decode(parts[2]);
                if (packed.length != DOTS * 4) continue;
                int[] dots = new int[DOTS];
                ByteBuffer.wrap(packed).asIntBuffer().get(dots);
                out.put(parts[0], new Entry(parts[1], dots, parts.length > 3 ? Long.parseLong(parts[3]) : 0));
            }
        } catch (IOException | IllegalArgumentException broken) {
            out.clear();
        }
        return out;
    }

    private void write() {
        changed = false;
        StringBuilder out = new StringBuilder();
        book.forEach((account, entry) -> {
            ByteBuffer packed = ByteBuffer.allocate(DOTS * 4);
            packed.asIntBuffer().put(entry.dots);
            out.append(account).append(' ').append(entry.skin).append(' ').append(Base64.getEncoder().encodeToString(packed.array())).append(' ').append(entry.day).append('\n');
        });
        try {
            Saver.write(file, stream -> stream.write(out.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (IOException full) {
            changed = true;
        }
    }
}
