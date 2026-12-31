package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import odyssey.preview.Scratch;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(60)
final class TwoGamesTest {
    private record Game(Process process, BufferedReader says) {
        void until(String word) throws IOException {
            for (String line = says.readLine(); !word.equals(line); line = says.readLine()) if (line == null) throw new AssertionError("The other game stopped before " + word);
        }

        void finish() throws Exception {
            until("done");
            assertTrue(process.waitFor(20, TimeUnit.SECONDS));
            assertEquals(0, process.exitValue());
        }
    }

    private final List<Game> games = new ArrayList<>();
    private final Path folder;

    private Game start(String what, int part) throws IOException {
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Xmx300M", "-XX:TieredStopAtLevel=1", "-cp", System.getProperty("java.class.path"), TwoGames.class.getName(), what, folder.toString(), Integer.toString(part))
            .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        Game game = new Game(process, new BufferedReader(new InputStreamReader(process.getInputStream())));
        games.add(game);
        return game;
    }

    @AfterEach
    void stop() { games.forEach(game -> game.process.destroyForcibly()); }

    private Painted open(String name) throws IOException { return new Painted(folder.resolve(name).resolve("painted.bin"), TwoGames.palette()); }

    private static int[] tile(Painted land, int level, int column, int row) {
        ByteBuffer out = ByteBuffer.allocateDirect(Source.BYTES);
        land.read(level, column, row, out);
        int[] pixels = new int[Source.SIDE * Source.SIDE];
        out.clear().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(pixels);
        return pixels;
    }

    private Set<String> differences(Painted land, List<int[]> wanted) throws IOException {
        Painted alone = open("alone" + System.nanoTime());
        for (int[] at : wanted) alone.paint(TwoGames.chunk(at[0], at[1]));
        Set<String> wrong = new TreeSet<>();
        for (int level = 0; level < 5; level++) for (int row = 0; row < Painted.GRID.rows(level); row++) for (int column = 0; column < Painted.GRID.columns(level); column++) {
            int number = Painted.GRID.tile(level, column, row);
            if (!land.has(number) && !alone.has(number)) continue;
            int[] a = tile(land, level, column, row), b = tile(alone, level, column, row);
            for (int i = 0; i < a.length; i++) if (a[i] != b[i]) wrong.add((column * 256 + (i & 255) >> 4 - level) + "," + (row * 256 + (i >> 8) >> 4 - level));
        }
        return wrong;
    }

    TwoGamesTest() throws IOException { folder = Scratch.folder(); }

    @Test
    void twoGamesPaintingTogetherLoseNothing() throws Exception {
        Game one = start("paint", 0), two = start("paint", 1);
        one.until("ready");
        two.until("ready");
        for (Game game : List.of(one, two)) {
            game.process.getOutputStream().write('\n');
            game.process.getOutputStream().flush();
        }
        one.finish();
        two.finish();
        assertEquals(Set.of(), differences(open("."), TwoGames.wide()));
    }

    @Test
    void nothingTouchesTheFileWhileAnotherGameDoes() throws Exception {
        Painted land = open(".");
        Map<String, Runnable> steps = Map.of("painting", () -> land.paint(TwoGames.chunk(-100, -300)), "forgetting", land::forget, "looking", land::refresh, "opening", () -> {
            try {
                open(".");
            } catch (IOException failed) {
                throw new UncheckedIOException(failed);
            }
        });
        for (var step : steps.entrySet()) {
            Game other = start("hold", 0);
            other.until("ready");
            var working = CompletableFuture.runAsync(step.getValue());
            assertThrows(TimeoutException.class, () -> working.get(250, TimeUnit.MILLISECONDS), step.getKey() + " did not wait");
            other.process.getOutputStream().write('\n');
            other.process.getOutputStream().flush();
            working.get(10, TimeUnit.SECONDS);
            other.finish();
        }
    }

    @Test
    void gamesThatStartTogetherWithoutAFileShareOne() throws Exception {
        List<Game> all = new ArrayList<>();
        for (int part = 0; part < 4; part++) all.add(start("first", part));
        for (Game game : all) game.until("ready");
        assertFalse(Files.exists(folder.resolve("painted.bin")));
        for (Game game : all) {
            game.process.getOutputStream().write('\n');
            game.process.getOutputStream().flush();
        }
        for (Game game : all) game.finish();
        List<int[]> wanted = new ArrayList<>();
        for (int part = 0; part < 4; part++) for (int i = 0; i < 20; i++) wanted.add(new int[] {TwoGames.LEFT + part * 8 + i % 5, TwoGames.TOP + i / 5});
        assertEquals(Set.of(), differences(open("."), wanted));
    }

    @Test
    void whatOneGameForgetsStaysForgottenInTheOther() throws Exception {
        Game one = start("paint-wait-paint", 0);
        one.until("ready");
        Painted third = open(".");
        assertTrue(differences(third, List.of()).size() > 1000);
        start("forget", 0).finish();
        one.process.getOutputStream().write('\n');
        one.process.getOutputStream().flush();
        one.finish();
        List<int[]> later = TwoGames.area(0, 1, TwoGames.SIDE * 2);
        assertEquals(Set.of(), differences(open("."), later));
        third.refresh();
        assertEquals(Set.of(), differences(third, later), "a game that only watched sees it too");
    }

    @Test
    void forgettingWhileAnotherGamePaintsAndDyingAtAnyMomentKeepsTheMapWhole() throws Exception {
        Game watcher = start("churn", 0);
        watcher.until("ready");
        for (int i = 0; i < 6; i++) {
            Game other = start(i % 2 == 0 ? "churn" : "forget-often", 0);
            other.until("ready");
            Thread.sleep(60 + i * 23);
            other.process.destroyForcibly().waitFor();
        }
        Thread.sleep(100);
        watcher.process.destroyForcibly().waitFor();
        Painted land = open(".");
        land.refresh();
        List<int[]> painted = TwoGames.area(0, 1, 0).stream().filter(at -> land.matches(TwoGames.chunk(at[0], at[1]))).toList();
        assertTrue(painted.size() > 50, painted.size() + " chunks");
        Set<String> wrong = differences(land, painted);
        assertTrue(wrong.size() <= 7 * 4, "seven deaths may leave at most the chunks they were writing, not " + wrong);
        for (int[] at : TwoGames.area(0, 1, 0)) land.paint(TwoGames.chunk(at[0], at[1]));
        assertEquals(Set.of(), differences(land, TwoGames.area(0, 1, 0)), "the next visit repairs everything");
        land.forget();
        assertEquals(Set.of(), differences(land, List.of()));
    }

    @Test
    void pinsAndMapStillSaveWithoutFileLocks() throws Exception {
        Files.createDirectory(folder.resolve("pins.lock"));
        Files.createDirectory(folder.resolve("painted.lock"));
        start("pins", 0).finish();
        assertEquals(30, new Gson().fromJson(Files.readString(folder.resolve("pins.json")), Pins.Pin[].class).length);
        var chunk = TwoGames.chunk(-100, -300);
        open(".").paint(chunk);
        assertTrue(open(".").matches(chunk));
    }

    @Test
    void twoGamesKeepEachOthersPins() throws Exception {
        Game one = start("pins", 0), two = start("pins", 1);
        one.finish();
        two.finish();
        Pins.Pin[] all = new Gson().fromJson(Files.readString(folder.resolve("pins.json")), Pins.Pin[].class);
        assertEquals(60, all.length);
        assertEquals(60, Set.of(all).size());
    }
}
