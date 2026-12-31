package odyssey.sidebar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import odyssey.preview.Invented;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class BookmarksTest {
    @Test void theNextSaveRetriesFailedEditsInOrder(@TempDir Path folder) throws Exception {
        var all = Invented.catalogue();
        Path file = folder.resolve("bookmarks.txt");
        var failed = new CountDownLatch(1);
        var pins = new Bookmarks(file, problem -> failed.countDown());
        try {
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (!pins.arrived() && System.nanoTime() < end) Thread.sleep(10);
            assertTrue(pins.arrived());
            Files.createDirectory(file);
            pins.toggle(all, 0);
            assertTrue(failed.await(5, TimeUnit.SECONDS));
            Files.delete(file);
            pins.toggle(all, 1);
        } finally {
            pins.flush();
        }
        assertEquals(List.of(Bookmarks.key(all, 0), Bookmarks.key(all, 1)), Files.readAllLines(file));
    }
}
