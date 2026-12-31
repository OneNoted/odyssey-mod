package odyssey.lookup;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.zip.GZIPInputStream;
import odyssey.lookup.Catalogue.Entry;
import odyssey.lookup.Catalogue.Feed;

public final class Positions {
    private static final Set<Feed> FEEDS = EnumSet.of(Feed.MARKERS, Feed.EVENTS, Feed.NODES);

    private Positions() {}

    public static int[] stored(Path lookup) throws IOException {
        try (InputStream in = Files.newInputStream(lookup)) {
            var lists = Cache.read(in, FEEDS);
            if (!lists.keySet().equals(FEEDS)) throw new IOException("The lookup file has no places");
            return flat(lists.values().stream().flatMap(List::stream).toList());
        }
    }

    public static int[] fetched(String agent) throws IOException {
        IntStream.Builder out = IntStream.builder();
        for (Feed feed : FEEDS) {
            var connection = (HttpURLConnection) URI.create("https://api.wynncraft.com/v3/" + feed.path).toURL().openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(10000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", agent);
            connection.setRequestProperty("Accept-Encoding", "gzip");
            try {
                if (connection.getResponseCode() != 200) throw new IOException(feed + " returned " + connection.getResponseCode());
                try (InputStream raw = connection.getInputStream(); InputStream in = "gzip".equals(connection.getContentEncoding()) ? new GZIPInputStream(raw) : raw) {
                    int[] one = flat(Wynn.parse(feed, in.readNBytes(24_000_000)));
                    if (one.length == 0) throw new IOException("Empty or invalid " + feed);
                    IntStream.of(one).forEach(out);
                }
            } finally {
                connection.disconnect();
            }
        }
        return out.build().toArray();
    }

    private static int[] flat(List<Entry> entries) {
        return entries.stream().flatMap(entry -> entry.details().sources().stream()).filter(Catalogue.Source::placed).flatMapToInt(at -> IntStream.of(at.x(), at.y(), at.z())).toArray();
    }
}
