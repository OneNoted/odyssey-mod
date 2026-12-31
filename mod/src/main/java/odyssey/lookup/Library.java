package odyssey.lookup;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.zip.GZIPInputStream;
import odyssey.lookup.Catalogue.Entry;
import odyssey.lookup.Catalogue.Feed;
import odyssey.settings.Saver;

public final class Library {
    private static final long HOUR = 3_600_000, SOON = 300_000;
    private static volatile Snapshot live = new Snapshot(null, null, null, null, 0);
    private static volatile String problem = "";
    private static volatile Runnable wake;
    private final Path cache, state;
    private final String agent;
    private final Consumer<String> problems;
    private final Properties headers = new Properties();
    private final EnumMap<Feed, List<Entry>> lists = new EnumMap<>(Feed.class);

    public record Snapshot(Catalogue catalogue, Search search, Relations relations, Names names, int version) {}

    public static String name(String shown) {
        int id = find(shown);
        return id == Names.UNKNOWN ? Names.clean(shown) : live.catalogue.name(id);
    }

    public static int find(String shown) {
        Names names = snapshot().names;
        return names == null ? Names.UNKNOWN : names.find(shown);
    }

    public static String problem() { return problem; }
    public static Snapshot snapshot() {
        if (wake != null) wake();
        return live;
    }


    public static void at(Path file, String agent, Consumer<String> problems) { wake = () -> new Library(file, agent, problems).load(); }

    private static synchronized void wake() {
        if (wake == null) return;
        Thread.ofPlatform().daemon().name("lookup").start(wake);
        wake = null;
    }

    private Library(Path file, String agent, Consumer<String> problems) {
        cache = file;
        state = file.resolveSibling("lookup.properties");
        this.agent = agent;
        this.problems = problems;
    }

    public static void show(Catalogue c) {
        if (c.size() == 0) return;
        Search search = new Search(c);
        search.browse(Results.ALL);
        search.browse(Results.ITEMS);
        live = new Snapshot(c, search, new Relations(c), new Names(c), live.version + 1);
    }
    private void publish() { show(new Catalogue(lists)); }

    private void load() {
        if (Files.exists(cache)) {
            try (var in = Files.newInputStream(cache)) {
                lists.putAll(Cache.read(in));
                publish();
            } catch (IOException ignored) {
                lists.clear();
            }
        }
        if (Files.exists(state)) {
            try (var in = Files.newInputStream(state)) {
                headers.load(in);
            } catch (IOException | IllegalArgumentException ignored) {
                headers.clear();
            }
        }
        if (live.catalogue == null) for (Feed feed : Feed.values()) headers.remove(feed.name());
        else if (live.catalogue.dated()) for (String end : new String[] {"", ".etag", ".modified"}) headers.remove(Feed.ITEMS + end);
        while (!Thread.currentThread().isInterrupted()) {
            long now = System.currentTimeMillis();
            var reserved = new Properties();
            reserved.putAll(headers);
            for (Feed feed : Feed.values()) {
                if (now >= due(feed)) reserved.setProperty(feed.name(), Long.toString(now + HOUR));
            }
            if (!reserved.equals(headers)) {
                save(reserved, false);
                refresh();
            }
            long next = Long.MAX_VALUE;
            for (Feed feed : Feed.values()) next = Math.min(next, due(feed));
            try {
                Thread.sleep(Math.max(1, next - System.currentTimeMillis()));
            } catch (InterruptedException stopped) {
                return;
            }
        }
    }

    private void refresh() {
        boolean changed = false;
        String failure = "";
        for (Feed feed : Feed.values()) {
            long now = System.currentTimeMillis();
            if (now < due(feed)) continue;
            headers.setProperty(feed.name(), Long.toString(now + HOUR));
            try {
                changed |= fetch(feed);
            } catch (IOException | RuntimeException failed) {
                failure = String.valueOf(failed.getMessage());
                headers.setProperty(feed.name(), Long.toString(System.currentTimeMillis() + SOON));
            }
        }
        if (changed) publish();
        problem = failure;
        if (live.catalogue == null && !failure.isEmpty()) problems.accept("Lookup unavailable: " + failure);
        save(headers, changed);
    }

    private void save(Properties values, boolean changed) {
        try {
            if (changed && live.catalogue != null) Saver.write(cache, live.catalogue::write);
            Saver.write(state, out -> values.store(out, null));
        } catch (IOException failed) {
            problems.accept("Could not save lookup: " + failed.getMessage());
        }
    }

    private long due(Feed feed) {
        try {
            return Math.max(Long.parseLong(headers.getProperty(feed.name(), "0")), Long.parseLong(headers.getProperty("pause", "0")));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private boolean fetch(Feed feed) throws IOException {
        var connection = (HttpURLConnection) URI.create("https://api.wynncraft.com/v3/" + feed.path).toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(10000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent", agent);
        connection.setRequestProperty("Accept-Encoding", "gzip");
        String etag = feed + ".etag", modified = feed + ".modified";
        if (lists.containsKey(feed)) {
            if (headers.containsKey(etag)) connection.setRequestProperty("If-None-Match", headers.getProperty(etag));
            if (headers.containsKey(modified)) connection.setRequestProperty("If-Modified-Since", headers.getProperty(modified));
        }
        try {
            int code = connection.getResponseCode();
            long now = System.currentTimeMillis();
            int retry = connection.getHeaderFieldInt("Retry-After", 0);
            long pause = connection.getHeaderFieldDate("Retry-After", now + retry * 1000L);
            if (code == 429 || connection.getHeaderFieldInt("RateLimit-Remaining", 1) == 0)
                pause = Math.max(pause, now + connection.getHeaderFieldInt("RateLimit-Reset", 60) * 1000L);
            if (pause > now) headers.setProperty("pause", Long.toString(pause));
            if (code == 304) return false;
            if (code != 200) throw new IOException(feed + " returned " + code);
            try (InputStream raw = connection.getInputStream();
                 InputStream in = "gzip".equals(connection.getContentEncoding()) ? new GZIPInputStream(raw) : raw) {
                var entries = Wynn.parse(feed, in.readNBytes(24_000_000));
                if (entries.isEmpty()) throw new IOException("Empty or invalid " + feed);
                lists.put(feed, entries);
                headers.remove(etag);
                headers.remove(modified);
                if (connection.getHeaderField("ETag") != null) headers.setProperty(etag, connection.getHeaderField("ETag"));
                if (connection.getLastModified() > 0) headers.setProperty(modified, connection.getHeaderField("Last-Modified"));
                return true;
            }
        } finally {
            connection.disconnect();
        }
    }
}
