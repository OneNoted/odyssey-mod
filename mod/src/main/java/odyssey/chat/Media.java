package odyssey.chat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import odyssey.Brand;
import odyssey.net.Download;
import odyssey.settings.Saver;

public final class Media {
    public static final Pattern EMOJI = Pattern.compile("<(a?):([a-zA-Z0-9_]{1,32}):([1-9][0-9]{0,19})>");
    public static final int LIMIT = 8 * 1024 * 1024;
    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private record Key(URI uri, int size) {}
    private final LinkedHashMap<Key, CompletableFuture<Film>> images = new LinkedHashMap<>(16, .75f, true);
    private final java.util.concurrent.ExecutorService pool = Executors.newFixedThreadPool(2, Thread.ofVirtual().factory());
    private final Path cache;

    public Media(Path cache) { this.cache = cache; }

    public static boolean ours(Path file) { return file.getFileName().toString().matches("[0-9a-f]{64}"); }

    public static URI allowed(String url) {
        try {
            URI uri = URI.create(url);
            if ("https".equals(uri.getScheme()) && ("cdn.discordapp.com".equals(uri.getRawAuthority()) || "media.discordapp.net".equals(uri.getRawAuthority()))
                && uri.getRawFragment() == null && uri.normalize().equals(uri)) return uri;
        } catch (IllegalArgumentException ignored) {}
        return null;
    }

    public synchronized CompletableFuture<Film> load(URI uri, int size) {
        if (allowed(uri.toString()) == null) return CompletableFuture.failedFuture(new IOException());
        var key = new Key(uri, size);
        var hit = images.get(key);
        if (hit != null && !hit.isCompletedExceptionally()) return hit;
        if (images.size() >= 12) images.entrySet().removeIf(entry -> entry.getValue().isDone());
        var image = CompletableFuture.supplyAsync(() -> {
            try { return fetch(uri, size); }
            catch (Exception failed) { throw new java.util.concurrent.CompletionException(new IOException("Picture unavailable")); }
        }, pool);
        images.put(key, image);
        image.whenComplete((data, error) -> {
            synchronized (this) {
                if (error != null || size > 64 || images.size() > 12) images.remove(key, image);
            }
        });
        return image;
    }

    public CompletableFuture<Path> save(URI uri, Path folder, String name) {
        if (allowed(uri.toString()) == null) return CompletableFuture.failedFuture(new IOException());
        return CompletableFuture.supplyAsync(() -> {
            try {
                Path held = cache.resolve(key(uri));
                if (!Files.isRegularFile(held)) fetch(uri, 64);
                Files.createDirectories(folder);
                String safe = safe(name);
                int dot = safe.lastIndexOf('.');
                for (int i = 1; i < 1000; i++) {
                    Path target = folder.resolve(i == 1 ? safe : safe.substring(0, dot) + "-" + i + safe.substring(dot));
                    try { return Files.copy(held, target); }
                    catch (java.nio.file.FileAlreadyExistsException taken) { continue; }
                }
                throw new IOException("Too many copies");
            } catch (Exception failed) { throw new java.util.concurrent.CompletionException(failed); }
        }, pool);
    }

    static String safe(String name) {
        String clean = name.replaceAll("[^A-Za-z0-9._-]", "_").replaceFirst("^[._]+", "");
        String end = clean.toLowerCase(java.util.Locale.ROOT).replaceFirst(".*(\\.(?:png|jpe?g|gif))$", "$1");
        if (!end.matches("\\.(png|jpe?g|gif)")) end = ".png";
        else clean = clean.substring(0, clean.length() - end.length());
        if (clean.matches("(?i)(con|aux|prn|nul|com[1-9]|lpt[1-9])([.].*)?")) clean = "_" + clean;
        return (clean.isEmpty() ? "picture" : clean.substring(0, Math.min(80, clean.length()))) + end;
    }

    private static final class Web { static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(TIMEOUT).build(); }

    public static String key(URI uri) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(uri.toASCIIString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    private Film fetch(URI uri, int size) throws Exception {
        Path path = cache.resolve(key(uri));
        if (Files.isRegularFile(path) && Files.size(path) <= LIMIT && Files.getLastModifiedTime(path).toMillis() > System.currentTimeMillis() - 86400000) {
            try { return Film.decode(Files.readAllBytes(path), size); }
            catch (IOException corrupt) { Files.deleteIfExists(path); }
        }
        var request = HttpRequest.newBuilder(uri).timeout(TIMEOUT).header("User-Agent", "guild-mod/" + Brand.VERSION).build();
        var answer = Web.HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (var body = new Download(answer.body())) {
            if (answer.statusCode() != 200 || answer.headers().firstValueAsLong("Content-Length").orElse(0) > LIMIT) throw new IOException();
            byte[] data = body.readNBytes(LIMIT + 1);
            Film image = Film.decode(data, size);
            try {
                Files.createDirectories(cache);
                try (var files = Files.list(cache)) {
                    var all = files.filter(Media::ours)
                        .sorted(java.util.Comparator.comparingLong(p -> p.toFile().lastModified())).toList();
                    long total = data.length + all.stream().mapToLong(p -> p.toFile().length()).sum();
                    for (var old : all) {
                        if (total <= 32L * 1024 * 1024) break;
                        total -= Files.size(old);
                        Files.deleteIfExists(old);
                    }
                }
                Saver.write(path, stream -> stream.write(data));
            } catch (IOException ignored) {}
            return image;
        }
    }

    public synchronized void remove(URI uri) {
        Runnable delete = () -> {
            try { Files.deleteIfExists(cache.resolve(key(uri))); }
            catch (Exception ignored) {}
        };
        images.entrySet().removeIf(entry -> {
            if (!entry.getKey().uri.equals(uri)) return false;
            entry.getValue().whenCompleteAsync((image, failure) -> delete.run(), pool);
            return true;
        });
        pool.execute(delete);
    }
}
