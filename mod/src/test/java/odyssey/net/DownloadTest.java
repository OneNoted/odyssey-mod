package odyssey.net;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class DownloadTest {
    @Test void silenceIsBoundedEvenAfterHeadersButProgressKeepsTheStreamAlive() throws Exception {
        InputStream source = new InputStream() {
            private boolean closed;
            private int count;
            @Override public synchronized int read() throws IOException {
                try {
                    if (count < 8) { Thread.sleep(25); return count++; }
                    while (!closed) wait(2000);
                    return -1;
                } catch (InterruptedException stopped) { throw new IOException(stopped); }
            }
            @Override public synchronized void close() { closed = true; notifyAll(); }
        };
        assertTimeoutPreemptively(Duration.ofSeconds(4), () -> {
            try (var body = new Download(source, Duration.ofMillis(160))) {
                for (int i = 0; i < 8; i++) assertEquals(i, body.read());
                assertThrows(java.net.SocketTimeoutException.class, () -> body.read());
            }
        });
    }

    @Test void bothWindowsSharingViolationsRetryButUnsupportedAtomicMovesDoNot() throws Exception {
        var attempts = new AtomicInteger();
        Install.retry(() -> {
            switch (attempts.incrementAndGet()) {
                case 1 -> throw new java.nio.file.AccessDeniedException("locked");
                case 2 -> throw new java.nio.file.FileSystemException("busy");
                default -> { return null; }
            }
        }, 0);
        assertEquals(3, attempts.get());
        assertThrows(java.nio.file.AtomicMoveNotSupportedException.class, () -> Install.retry(() -> {
            attempts.incrementAndGet();
            throw new java.nio.file.AtomicMoveNotSupportedException("a", "b", "unsupported");
        }, 0));
        assertEquals(4, attempts.get());
    }
}
