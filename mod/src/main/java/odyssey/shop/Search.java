package odyssey.shop;

import java.io.IOException;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;

final class Search {
    static final Duration GAP = Duration.ofMillis(500), PAUSE = Duration.ofSeconds(30);
    private static final long STALE = Duration.ofMillis(500).toNanos(), AGAIN = Duration.ofMinutes(10).toNanos();
    private static final int MOST = 512;

    interface Found { void accept(String account, String textures) throws Exception; }

    private final Portraits.Lookup lookup;
    private final Duration gap, pause;
    private final Found found;
    private final LongSupplier clock;
    private final Set<String> wanted = new LinkedHashSet<>();
    private final Map<String, Long> tried = new HashMap<>();
    private Set<String> visible = Set.of();
    private long looked, next, broke;
    private int failures;
    private boolean running;

    Search(Portraits.Lookup lookup, Duration gap, Duration pause, LongSupplier clock, Found found) {
        this.clock = clock;
        looked = clock.getAsLong() - STALE;
        next = clock.getAsLong();
        this.lookup = lookup;
        this.gap = gap;
        this.pause = pause;
        this.found = found;
    }

    synchronized void want(String account) {
        if (wanted.contains(account)) return;
        if (wanted.size() >= MOST) {
            String gone = wanted.stream().filter(waiting -> !visible.contains(waiting)).findFirst().orElse(null);
            if (gone == null) return;
            wanted.remove(gone);
        }
        wanted.add(account);
        if (!running) Thread.ofVirtual().name("faces").start(this::run);
        running = true;
        notifyAll();
    }

    synchronized void seen(Set<String> visible) {
        long now = clock.getAsLong();
        boolean back = now - looked >= STALE, changed = visible != this.visible || back;
        if (back && failures > 0) next = Math.min(next, broke + pause.toNanos());
        this.visible = visible;
        looked = now;
        if (changed && !wanted.isEmpty()) notifyAll();
    }

    synchronized void failed(String account) {
        tried.remove(account);
        want(account);
        broke = clock.getAsLong();
        failures = Math.min(failures + 1, 5);
        next = broke + pause.toNanos() * Math.min(20, 1L << failures - 1);
    }

    private synchronized void worked() { failures = 0; }

    private synchronized String take() throws InterruptedException {
        for (;;) {
            long now = clock.getAsLong();
            boolean watched = now - looked < STALE;
            if (watched && now >= next) for (String account : wanted) {
                Long last = tried.get(account);
                if (!visible.contains(account) || last != null && now - last < AGAIN) continue;
                wanted.remove(account);
                tried.put(account, now);
                next = now + gap.toNanos();
                return account;
            }
            wait(watched && now < next ? Math.max(1, (next - now) / 1_000_000) : 0);
        }
    }

    private void run() {
        try {
            for (;;) {
                String account = take();
                try {
                    String textures = lookup.textures(account);
                    if (textures == null) throw new IOException("No answer");
                    found.accept(account, textures);
                    worked();
                } catch (InterruptedException stopped) {
                    throw stopped;
                } catch (Exception unavailable) {
                    failed(account);
                }
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }
}
