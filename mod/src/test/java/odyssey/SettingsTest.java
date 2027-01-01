package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import odyssey.preview.Invented;
import odyssey.settings.Setting;
import odyssey.settings.Settings;
import odyssey.sidebar.ProfileGame;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class SettingsTest {
    private final List<String> problems = new ArrayList<>();
    @TempDir
    Path folder;

    @AfterEach
    void defaults() {
        Settings.all().forEach(SettingsTest::reset);
        Settings.flush();
        Settings.load(folder.resolve("nothing.json"), mod -> false, problems::add);
    }

    private static <T> void reset(Setting<T> setting) { setting.set(setting.fallback); }

    private Path load(String text) throws IOException {
        Path file = folder.resolve("test.json");
        Files.writeString(file, text);
        Settings.load(file, mod -> false, problems::add);
        return file;
    }

    private Path previous() throws IOException {
        return Files.createDirectories(folder.resolve(Brand.ID)).resolve("config.json");
    }

    private Path start() {
        var file = folder.resolve(Brand.ID + ".json");
        Settings.load(file, mod -> false, problems::add);
        Settings.flush();
        assertTrue(problems.isEmpty());
        return file;
    }

    private Process start(int index) throws Exception {
        return new ProcessBuilder(ProcessHandle.current().info().command().orElseThrow(), "-Xmx64m", "-XX:+UseSerialGC",
            "-cp", System.getProperty("java.class.path"), ProfileGame.class.getName(), folder.toString(), Integer.toString(index))
            .redirectError(ProcessBuilder.Redirect.INHERIT).start();
    }

    private static void finish(Process game) throws Exception {
        game.getOutputStream().write(1);
        game.getOutputStream().flush();
        assertTrue(game.waitFor(15, java.util.concurrent.TimeUnit.SECONDS));
        assertEquals(0, game.exitValue());
    }

    @Test void aSecondGameOnlySavesItsOwnChanges() throws Exception { sharedProfile(); }

    @Test void settingsBookmarksAndLayoutsStillSaveWithoutFileLocks() throws Exception {
        for (String name : List.of("prefs.json.lock", "bookmarks.lock", "hud.lock")) Files.createDirectory(folder.resolve(name));
        sharedProfile();
    }

    @Test void theNextChangeRetriesSettingsThatCouldNotBeWritten() throws IOException {
        Path file = folder.resolve("prefs.json");
        Settings.load(file, mod -> false, problems::add);
        Files.createDirectory(file);
        Settings.SIDEBAR.set(false);
        Settings.flush();
        assertEquals(1, problems.size());
        Files.delete(file);
        Settings.PING_VOLUME.set(30);
        Settings.flush();
        String saved = Files.readString(file);
        assertTrue(saved.contains(Settings.SIDEBAR.key) && saved.contains(Settings.PING_VOLUME.key), saved);
    }

    private void sharedProfile() throws Exception {
        var all = Invented.catalogue();
        Files.write(folder.resolve("list.txt"), List.of(all.kind(0) + "/" + all.name(0), all.kind(2) + "/" + all.name(2)));
        Files.writeString(folder.resolve("hud.txt"), "slot\t0\n");
        Process a = start(0), b = start(1);
        try {
            for (var game : List.of(a, b)) {
                long end = System.nanoTime() + 15_000_000_000L;
                while (game.isAlive() && !game.inputReader().ready() && System.nanoTime() < end) Thread.sleep(10);
                assertTrue(game.inputReader().ready());
                assertEquals("ready", game.inputReader().readLine());
            }
            finish(a);
            finish(b);
            finish(start(2));
        } finally {
            a.destroyForcibly();
            b.destroyForcibly();
        }
    }

    @Test void carriedNameMotionBooleanDoesNotStopOtherMotion() throws IOException {
        Files.writeString(folder.resolve(Brand.ID + ".json"), "{\"look.names\":false}");
        start();
        assertFalse(Settings.NAME_MOTION.get());
        assertTrue(Settings.MOTION.get());
    }

    @Test void aFailedFirstSaveKeepsTheImportedSettings() throws Exception { retryImport(false); }

    @Test void changingAnImportedValueWinsOverTheFailedFirstSave() throws Exception { retryImport(true); }

    private void retryImport(boolean changeImported) throws Exception {
        Path config = Files.createDirectory(folder.resolve("config"));
        Path file = config.resolve(Brand.ID + ".json");
        Path backup = folder.resolve("aside");
        Files.writeString(Files.createDirectory(config.resolve(Brand.ID)).resolve("config.json"),
            "{\"autoConnect\":false,\"bridgeVisible\":false}");
        var field = Settings.class.getDeclaredField("DISK");
        field.setAccessible(true);
        var writer = (java.util.concurrent.ExecutorService) field.get(null);
        writer.submit(() -> {
            Settings.load(file, mod -> false, problems::add);
            Files.move(config, backup);
            Files.createFile(config);
            return null;
        }).get();
        Settings.flush();
        assertEquals(1, problems.size());
        Files.delete(config);
        Files.move(backup, config);
        if (changeImported) Settings.BRIDGE.set(true);
        else Settings.PING_VOLUME.set(30);
        Settings.flush();
        String saved = Files.readString(file);
        assertTrue(saved.contains(Settings.VISIBLE.key), saved);
        assertEquals(!changeImported, saved.contains(Settings.BRIDGE.key), saved);
        if (!changeImported) assertTrue(saved.contains(Settings.PING_VOLUME.key), saved);
    }

    @Test void firstStartKeepsPreferencesAndLeavesThePreviousFileAlone() throws IOException {
        String old = """
            {"autoConnect":false,"bridgeVisible":false,"discordRankOverrides":false,
             "animatedRoleColors":false,"checkUpdates":false,"autoUpdate":true}
            """;
        Files.writeString(previous(), old);
        var file = start();
        for (var setting : List.of(Settings.BRIDGE, Settings.VISIBLE, Settings.ROLE_COLORS, Settings.NAME_MOTION))
            assertFalse(setting.get());
        assertTrue(Settings.MOTION.get());
        assertTrue(Files.readString(file).contains("look.names"));
        assertEquals("Off", Settings.UPDATES.get());
        assertEquals(old, Files.readString(previous()));
        assertFalse(Files.readString(file).contains("autoConnect"));
        Settings.BRIDGE.set(true);
        Settings.flush();
        start();
        assertTrue(Settings.BRIDGE.get());
        assertEquals(old, Files.readString(previous()));
    }

    @Test void anUpdatePromptIsNotAnOptOut() throws IOException {
        Files.writeString(previous(), "{\"autoUpdate\":false,\"checkUpdates\":true}");
        start();
        assertEquals("Ask first", Settings.UPDATES.get());
    }

    @Test void missingSettingsUseDefaultsAndOnlyImportOnce() throws IOException {
        assertTrue(Files.isRegularFile(start()));
        Files.writeString(previous(), "{\"autoConnect\":false}");
        start();
        assertTrue(Settings.BRIDGE.get());
    }

    @Test void keepKnownBooleansAlongsideFutureFieldsAndMistypedValues() throws IOException {
        String old = """
            {"autoConnect":false,"version":2,"bridgeVisible":false,"other":{"value":"invented-private-value"},
             "checkUpdates":false,"autoUpdate":false,"animatedRoleColors":"false"}
            """;
        Files.writeString(previous(), old);
        var file = start();
        assertFalse(Settings.BRIDGE.get());
        assertFalse(Settings.VISIBLE.get());
        assertEquals("Off", Settings.UPDATES.get());
        assertTrue(Settings.MOTION.get());
        assertTrue(Settings.NAME_MOTION.get());
        assertFalse(Files.readString(file).contains("invented-private-value"));
        assertEquals(old, Files.readString(previous()));
    }

    @Test void brokenSettingsAreIgnoredAsAWholeWithoutLeakingTheirContents() throws IOException {
        for (String invalid : List.of("{", "null", "{\"autoConnect\":false} trailing", "{\"autoConnect\":false,\"private\":")) {
            Files.writeString(previous(), invalid);
            Path file = start();
            assertTrue(Settings.BRIDGE.get() && Settings.VISIBLE.get() && "When I quit".equals(Settings.UPDATES.get()));
            assertEquals(invalid, Files.readString(previous()));
            assertFalse(Files.readString(file).contains("invented-private-value"));
            Files.delete(file);
        }
    }

    @Test
    void aChangeIsSavedAtOnceAndKeepsWhatItDoesNotKnow() throws IOException {
        Path file = load("{\"ping.volume\": \"30\", \"from.tomorrow\": [1, 2]}");
        assertEquals(30, Settings.PING_VOLUME.get());
        Settings.QUIET_HOURS.set(true);
        Settings.flush();
        String saved = Files.readString(file);
        assertTrue(saved.contains("ping.quiet"), saved);
        assertTrue(saved.contains("\"ping.volume\": \"30\"") && saved.contains("from.tomorrow"), saved);
        assertFalse(saved.contains("ping.roles"), "defaults are not written, so a later default still reaches this player");
        assertEquals(List.of(), problems);
    }

    @Test
    void aWrongValueLosesOnlyItself() throws IOException {
        load("{\"ping.volume\": \"300\", \"ping.sound\": \"Chime\"}");
        assertEquals(60, Settings.PING_VOLUME.get());
        assertEquals("Chime", Settings.PING_SOUND.get());
        assertEquals(1, problems.size());
        assertTrue(problems.getFirst().contains("That has to be a whole number from 0 to 100"), problems.getFirst());
    }

    @Test
    void aBrokenFileIsKeptAside() throws IOException {
        Path file = load("{ not json");
        assertEquals("{ not json", Files.readString(folder.resolve("test.json.broken")));
        assertFalse(Files.exists(file));
        assertEquals(1, problems.size());
    }

    @Test
    void wynntilsLocksTheNamePingAndSaysWhy() {
        Settings.load(folder.resolve("none.json"), "wynntils"::equals, problems::add);
        assertFalse(Settings.NAME_PING.get());
        assertEquals("Wynntils already plays a sound", Settings.NAME_PING.locked());
    }

    @Test
    void everySettingChecksWhatItIsGiven() {
        assertThrows(IllegalArgumentException.class, () -> Settings.ROLE_PING.write("maybe"));
        assertThrows(IllegalArgumentException.class, () -> Settings.PING_SOUND.write("Trumpet"));
        assertThrows(IllegalArgumentException.class, () -> Settings.PING_VOLUME.write("-5"));
        Settings.PING_VOLUME.write("45%");
        Settings.PING_SOUND.write("one BELL");
        assertEquals("45%", Settings.PING_VOLUME.shown());
        assertEquals("One bell", Settings.PING_SOUND.get());
        for (Setting<?> setting : Settings.all()) {
            assertTrue(setting.key.matches("[a-z]+\\.[a-z]+"), setting.key);
            assertFalse(setting.label.isBlank(), setting.key);
        }
    }
}
