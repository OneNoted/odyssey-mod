package odyssey.map;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class Worker {
    private static final ExecutorService THREAD = Executors.newSingleThreadExecutor(work -> {
        Thread thread = Thread.ofPlatform().daemon().name("map").unstarted(work);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });
    static volatile Consumer<String> problems = text -> {};

    private Worker() {}

    public static void run(Runnable work) {
        THREAD.execute(() -> {
            try {
                work.run();
            } catch (RuntimeException broken) {
                problems.accept("The map could not finish a step: " + broken);
            } catch (InternalError full) {
                WorldMap.lost(full);
            }
        });
    }

    public static void finish() {
        try {
            THREAD.submit(() -> {}).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException slow) {
            problems.accept("The map is still busy.");
        }
    }
}
