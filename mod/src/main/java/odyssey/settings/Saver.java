package odyssey.settings;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.locks.LockSupport;

public final class Saver {
    public interface Content { void write(OutputStream out) throws IOException; }

    private static final int TRIES = 20;
    private static final long PAUSE = 25_000_000;

    private Saver() {}

    public static void write(Path target, Content content) throws IOException {
        Path folder = target.toAbsolutePath().getParent();
        Files.createDirectories(folder);
        Path fresh = Files.createTempFile(folder, target.getFileName().toString(), ".new");
        try {
            try (OutputStream out = Files.newOutputStream(fresh)) {
                content.write(out);
            }
            replace(fresh, target);
        } finally {
            Files.deleteIfExists(fresh);
        }
    }

    private static void replace(Path fresh, Path target) throws IOException {
        for (int tries = 0; ; tries++) try {
            Files.move(fresh, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return;
        } catch (FileSystemException open) {
            if (tries == TRIES || !Files.exists(fresh)) throw open;
            LockSupport.parkNanos(PAUSE);
        }
    }
}
