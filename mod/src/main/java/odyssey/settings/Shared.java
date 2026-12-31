package odyssey.settings;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public final class Shared {
    public interface Step { void run() throws IOException; }

    private final Path file;
    private FileChannel channel;

    public Shared(Path file) { this.file = file; }

    private FileLock acquire() {
        try {
            if (channel == null || !channel.isOpen()) {
                Files.createDirectories(file.toAbsolutePath().getParent());
                channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            }
            return channel.lock();
        } catch (IOException | UnsupportedOperationException | SecurityException | java.nio.channels.OverlappingFileLockException unavailable) {
            return null;
        }
    }

    public synchronized void alone(Step step) throws IOException {
        FileLock lock = acquire();
        try (lock) { step.run(); }
    }
}
