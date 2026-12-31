package odyssey.net;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.time.Duration;

public final class Download extends FilterInputStream {
    private final Thread timer;
    private volatile long last = System.nanoTime();
    private volatile boolean expired;

    public Download(InputStream body) { this(body, Duration.ofSeconds(30)); }

    public Download(InputStream body, Duration silence) {
        super(body);
        timer = Thread.startVirtualThread(() -> {
            try {
                for (;;) {
                    long remaining = silence.toNanos() - (System.nanoTime() - last);
                    if (remaining <= 0) break;
                    Thread.sleep(Duration.ofNanos(remaining));
                }
                expired = true;
                body.close();
            } catch (IOException | InterruptedException stopped) {}
        });
    }

    private int progress(int result) throws SocketTimeoutException {
        if (expired) throw new SocketTimeoutException("Download stopped responding");
        if (result >= 0) last = System.nanoTime();
        return result;
    }

    @Override public int read() throws IOException { return progress(in.read()); }

    @Override public int read(byte[] b, int off, int len) throws IOException {
        return progress(in.read(b, off, len));
    }

    @Override public void close() throws IOException {
        timer.interrupt();
        super.close();
    }
}
