package odyssey.map;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;

public final class Claims {
    public record Answer(int status, String tag, String body) {}
    public interface Web { Answer ask(String tag) throws IOException, InterruptedException; }

    static final long EVERY = 30_000_000_000L, KEEP = 300_000_000_000L;
    private static final int MOST = 256 * 1024;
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
        start(tag -> fetch(list, agent, tag, TIMEOUT), there);
    }

    public static void start(Web web) { start(web, () -> true); }

    private static void start(Web web, BooleanSupplier there) {
        only = web == null ? null : new Claims(web, work -> Thread.ofVirtual().name("territories").start(work), there);
    }

    static Claims known() { return only; }

    private static final class Net { static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(TIMEOUT).build(); }

    private static final class Limited implements HttpResponse.BodySubscriber<byte[]> {
        private final HttpResponse.BodySubscriber<byte[]> all = HttpResponse.BodySubscribers.ofByteArray();
        private Flow.Subscription source;
        private long size;

        @Override
        public CompletionStage<byte[]> getBody() { return all.getBody(); }

        @Override
        public void onSubscribe(Flow.Subscription from) { all.onSubscribe(source = from); }

        @Override
        public void onNext(List<ByteBuffer> some) {
            for (ByteBuffer one : some) size += one.remaining();
            if (size <= MOST) all.onNext(some);
            else {
                source.cancel();
                all.onError(new IOException("The list of territories is too long"));
            }
        }

        @Override
        public void onError(Throwable broken) { all.onError(broken); }

        @Override
        public void onComplete() { if (size <= MOST) all.onComplete(); }
    }

    static Answer fetch(URI list, String agent, String tag, Duration most) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(list).header("User-Agent", agent).header("Accept", "application/json");
        if (tag != null) request.header("If-None-Match", tag);
        var running = Net.HTTP.sendAsync(request.build(), head -> new Limited());
        try {
            var answer = running.get(most.toMillis(), TimeUnit.MILLISECONDS);
            return new Answer(answer.statusCode(), answer.headers().firstValue("ETag").orElse(null), new String(answer.body(), StandardCharsets.UTF_8));
        } catch (TimeoutException slow) {
            throw new IOException("No whole answer after " + most.toSeconds() + " s", slow);
        } catch (ExecutionException failed) {
            throw new IOException(failed.getCause());
        } finally {
            running.cancel(true);
        }
    }

    void opened() { gone = false; }

    Owners look(long now) {
        if (owners != Owners.NONE && now - seen > KEEP) owners = Owners.NONE;
        if (busy || gone || ever && now - asked < EVERY || !there.getAsBoolean()) return owners;
        busy = ever = true;
        asked = now;
        runs.execute(() -> {
            try {
                Answer answer = web.ask(owners == Owners.NONE ? null : tag);
                if (answer.status == 200) {
                    owners = Owners.read(answer.body);
                    tag = answer.tag;
                    seen = now;
                    told = false;
                } else if (answer.status == 304) {
                    seen = now;
                    told = false;
                }
                else if (answer.status == 404) gone = true;
            } catch (IOException | RuntimeException missing) {
                if (!told) Worker.problems.accept("The owners of the territories are not available: " + missing);
                told = true;
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            } finally {
                busy = false;
            }
        });
        return owners;
    }
}
