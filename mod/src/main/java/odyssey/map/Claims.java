package odyssey.map;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import odyssey.net.Download;

public final class Claims {
    public record Answer(int status, String tag, String body) {}
    public interface Web { Answer ask(String tag) throws IOException, InterruptedException; }

    private static final class Net { static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(TIMEOUT).build(); }

    static final long EVERY = 10_000_000_000L, KEEP = 300_000_000_000L;
    private static final int MOST = 512 * 1024;
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static volatile Claims only;
    private final Web web;
    private final Executor runs;
    private final BooleanSupplier there;
    private volatile Owners owners = Owners.NONE;
    private volatile boolean busy, gone;
    private volatile long seen;
    private long asked;
    private boolean ever, told;
    private String tag;

    Claims(Web web, Executor runs, BooleanSupplier there) {
        this.web = web;
        this.runs = runs;
        this.there = there;
    }

    public static void start(String server, String agent, BooleanSupplier there) {
        URI list = URI.create(server).resolve("/api/v3/territories");
        only = new Claims(tag -> fetch(list, agent, tag, TIMEOUT), Claims::apart, there);
    }

    public static void start(Web web) { only = web == null ? null : new Claims(web, Claims::apart, () -> true); }
    private static void apart(Runnable work) { Thread.ofVirtual().name("territories").start(work); }
    static Claims known() { return only; }

    static Answer fetch(URI list, String agent, String tag, Duration silence) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(list).timeout(TIMEOUT).header("User-Agent", agent).header("Accept", "application/json");
        if (tag != null) request.header("If-None-Match", tag);
        var answer = Net.HTTP.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = new Download(answer.body(), silence)) {
            byte[] body = in.readNBytes(MOST + 1);
            if (body.length > MOST) throw new IOException("The list of territories is too long");
            return new Answer(answer.statusCode(), answer.headers().firstValue("ETag").orElse(null), new String(body, StandardCharsets.UTF_8));
        }
    }

    void opened() { gone = false; }

    Owners look(long now) {
        if (owners != Owners.NONE && now - seen > KEEP) owners = Owners.NONE;
        if (busy || gone || ever && now - asked < EVERY || !there.getAsBoolean()) return owners;
        busy = ever = true;
        asked = now;
        runs.execute(() -> ask(now));
        return owners;
    }

    private void ask(long now) {
        try {
            Answer answer = web.ask(owners == Owners.NONE ? null : tag);
            gone = answer.status == 404;
            if (answer.status != 200 && answer.status != 304) return;
            if (answer.status == 200) {
                owners = Owners.read(answer.body);
                tag = answer.tag;
            }
            seen = now;
            told = false;
        } catch (IOException | RuntimeException missing) {
            if (!told) Worker.problems.accept("The owners of the territories are not available: " + missing);
            told = true;
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } finally {
            busy = false;
        }
    }
}
