package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import odyssey.chat.Media;
import odyssey.settings.Folders;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class FoldersTest {
    private static final Set<String> MADE_BY_THE_PLAYER = Set.of("settings", "pins", "bookmarks", "hud");
    private static final URI PICTURE = URI.create("https://cdn.discordapp.com/attachments/1/2/invented.png");
    private final List<String> problems = new ArrayList<>();
    @TempDir
    Path game;
    private Path old;
    private Folders folders;

    @BeforeEach
    void prepare() {
        old = game.resolve("config").resolve(Brand.ID);
        folders = new Folders(game, game.resolve("config"));
    }

    private static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
        Files.setLastModifiedTime(file, FileTime.fromMillis(1_700_000_000_000L));
    }

    private Map<String, String> contents() throws IOException {
        Map<String, String> out = new TreeMap<>();
        try (Stream<Path> all = Files.walk(game)) {
            for (Path one : all.toList()) out.put(game.relativize(one).toString(), Files.isSymbolicLink(one) ? "link to " + Files.readSymbolicLink(one)
                : Files.isDirectory(one, LinkOption.NOFOLLOW_LINKS) ? "folder" : Files.getLastModifiedTime(one) + " " + Arrays.toString(Files.readAllBytes(one)));
        }
        return out;
    }

    private Path cached(String name) throws IOException {
        for (String file : List.of("lookup.bin", "lookup.properties", "painted.bin", "heads.txt")) write(old.resolve(file), "old " + file);
        Path picture = old.resolve("pictures").resolve(name);
        write(picture, "old picture");
        return picture;
    }

    @Test
    void onlyWhatThePlayerMadeLivesInConfig() throws ReflectiveOperationException {
        int caches = 0;
        for (Method method : Folders.class.getDeclaredMethods()) {
            if (method.isSynthetic() || method.getReturnType() != Path.class || method.getParameterCount() > 0) continue;
            Path path = (Path) method.invoke(folders);
            boolean made = MADE_BY_THE_PLAYER.contains(method.getName());
            Path wanted = game.resolve(made ? "config" : "." + Brand.ID + (method.getName().equals("painted") ? "-map" : "-cache"));
            assertTrue(path.startsWith(wanted), method.getName() + " is " + path + ", not in " + wanted);
            if (!made) caches++;
        }
        assertTrue(caches >= 3, "the check found no caches");
    }

    @Test
    void theOldCachesGoAndBothModsKeepTheirFiles() throws Exception {
        write(old.resolve("config.json"), "{\"autoConnect\":false}");
        write(old.resolve("pins.json"), "[]");
        write(old.resolve("updates/pending.jar"), "a jar");
        write(old.resolve("updates/lookup.bin"), "not ours");
        write(old.resolve("updates/pictures/" + Media.key(PICTURE)), "not ours");
        write(old.resolve("lookup.bin.bak"), "a copy");
        if (Files.notExists(old.resolve("PINS.JSON"))) write(old.resolve("Painted.bin"), "another name");
        write(game.resolve("config").resolve(Brand.ID + ".json"), "{}");
        write(game.resolve("config/other/lookup.bin"), "another mod's");
        write(game.resolve("lookup.bin"), "the player's");
        write(folders.lookup(), "new");
        Map<String, String> before = contents();
        cached(Media.key(PICTURE));
        folders.sweep(problems::add);
        assertEquals(before, contents());
        assertEquals(List.of(), problems);
        folders.sweep(problems::add);
        assertEquals(before, contents());
    }

    @Test
    void picturesThatAreNotOursStayWithTheirFolder() throws Exception {
        for (String name : List.of("holiday.png", "a".repeat(63), "A".repeat(64), "a".repeat(64) + ".png")) write(old.resolve("pictures").resolve(name), "the player's");
        write(old.resolve("pictures/" + "b".repeat(64) + "/inside"), "a folder with our kind of name");
        Map<String, String> before = contents();
        Path ours = cached(Media.key(PICTURE));
        assertTrue(Files.exists(ours));
        folders.sweep(problems::add);
        assertEquals(before, contents());
        assertEquals(List.of(), problems);
    }

    @Test
    void linksAreNeverFollowedOrDeleted() throws Exception {
        Path outside = game.resolve("outside");
        write(outside.resolve("lookup.bin"), "outside");
        write(outside.resolve(Media.key(PICTURE)), "outside");
        Files.createDirectories(old);
        try {
            Files.createSymbolicLink(old.resolve("lookup.bin"), outside.resolve("lookup.bin"));
        } catch (IOException | UnsupportedOperationException refused) {
            org.junit.jupiter.api.Assumptions.abort("This system lets nobody make links: " + refused);
        }
        Files.createSymbolicLink(old.resolve("pictures"), outside);
        Map<String, String> before = contents();
        folders.sweep(problems::add);
        assertEquals(before, contents());

        Files.delete(old.resolve("pictures"));
        Files.createDirectory(old.resolve("pictures"));
        Files.createSymbolicLink(old.resolve("pictures").resolve(Media.key(PICTURE)), outside.resolve(Media.key(PICTURE)));
        before = contents();
        folders.sweep(problems::add);
        assertEquals(before, contents());

        Path elsewhere = game.resolve("elsewhere");
        Files.createDirectories(elsewhere.resolve("config"));
        Files.createSymbolicLink(elsewhere.resolve("config").resolve(Brand.ID), outside);
        before = contents();
        new Folders(elsewhere, elsewhere.resolve("config")).sweep(problems::add);
        assertEquals(before, contents());
        assertEquals(List.of(), problems);
    }

    @Test
    void namesInTheWrongShapeStay() throws IOException {
        write(old.resolve("lookup.bin/inside"), "a folder");
        write(old.resolve("pictures"), "a file");
        Map<String, String> before = contents();
        folders.sweep(problems::add);
        assertEquals(before, contents());
        assertEquals(List.of(), problems);
    }

    @Test
    void nothingToSweepIsFine() {
        folders.sweep(problem -> { throw new UncheckedIOException(new IOException(problem)); });
        assertFalse(Files.exists(old));
    }
}
