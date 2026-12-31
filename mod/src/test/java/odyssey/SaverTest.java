package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import odyssey.settings.Saver;
import odyssey.settings.Shared;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class SaverTest {
    @TempDir
    Path folder;

    private static void save(Path file, String text) throws IOException { Saver.write(file, out -> out.write(text.getBytes(StandardCharsets.UTF_8))); }

    private List<String> names() throws IOException {
        try (Stream<Path> all = Files.list(folder)) {
            return all.map(one -> one.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void aFailedStepRunsOnceWithOrWithoutTheLock() throws IOException {
        Shared shared = new Shared(folder.resolve("busy.lock"));
        Shared other = new Shared(folder.resolve("busy.lock"));
        Shared unavailable = new Shared(Files.createDirectory(folder.resolve("no.lock")));
        IOException failure = new IOException("step failed");
        int[] calls = {0};
        Shared.Step step = () -> { calls[0]++; throw failure; };
        assertEquals(failure, assertThrows(IOException.class, () -> shared.alone(step)));
        assertEquals(failure, assertThrows(IOException.class, () -> unavailable.alone(step)));
        shared.alone(() -> assertEquals(failure, assertThrows(IOException.class, () -> other.alone(step))));
        assertEquals(3, calls[0]);
    }

    @Test
    void aFileIsReplacedWholeAndNothingIsLeftBehind() throws IOException {
        Path file = folder.resolve("one.json");
        save(file, "a long first text");
        save(file, "short");
        assertEquals("short", Files.readString(file));
        assertEquals(List.of("one.json"), names());
        save(folder.resolve("new").resolve("deep.json"), "made");
        assertEquals("made", Files.readString(folder.resolve("new/deep.json")));
    }

    @Test
    void aFailureKeepsTheOldFile() throws IOException {
        Path file = Files.writeString(folder.resolve("one.json"), "old");
        assertThrows(IOException.class, () -> Saver.write(file, out -> {
            out.write(1);
            throw new IOException("half way");
        }));
        assertThrows(IllegalStateException.class, () -> Saver.write(file, out -> { throw new IllegalStateException(); }));
        assertEquals("old", Files.readString(file));
        assertEquals(List.of("one.json"), names());
    }

    @Test
    void whenItCannotBeReplacedItGivesUpAndCleansUp() throws IOException {
        Files.createDirectories(folder.resolve("taken/inside"));
        assertThrows(IOException.class, () -> save(folder.resolve("taken"), "never"));
        assertEquals(List.of("taken"), names());
    }

    @Test
    void aFileThatIsOpenElsewhereIsReplacedAsSoonAsItIsFree() throws IOException {
        Path file = Files.writeString(folder.resolve("one"), "old");
        var reader = Files.newInputStream(file);
        Thread.startVirtualThread(() -> {
            try {
                Thread.sleep(120);
                reader.close();
            } catch (InterruptedException | IOException stopped) {
                throw new IllegalStateException(stopped);
            }
        });
        save(file, "new");
        assertEquals("new", Files.readString(file));
    }

    @Test
    void manyWritersNeverMixTheirTexts() throws IOException {
        Path file = folder.resolve("one");
        IntStream.range(0, 200).parallel().forEach(i -> {
            try {
                save(file, String.valueOf(i % 10).repeat(5000));
            } catch (IOException failed) {
                throw new java.io.UncheckedIOException(failed);
            }
        });
        String text = Files.readString(file);
        assertEquals(text.substring(0, 1).repeat(5000), text);
        assertEquals(List.of("one"), names());
    }
}
