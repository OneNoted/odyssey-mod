package odyssey.net;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import odyssey.Brand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReceiptTest {
    @TempDir Path mods;
    private Path jar, legacy, version, hash, rollback;

    private Path mod(String name, String id) throws Exception { return mod(name, id, ""); }

    private Path mod(String name, String id, String extra) throws Exception {
        Path path = mods.resolve(name);
        try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(path))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("fabric.mod.json"));
            zip.write(("{\"id\":\"" + id + "\",\"version\":\"" + Brand.VERSION + "\"" + extra + "}").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        return path;
    }

    @BeforeEach void install() throws Exception {
        jar = mod(Brand.ID + ".jar", Brand.ID);
        legacy = Files.createDirectory(mods.resolve("." + Brand.ID + "-update"));
        version = Files.writeString(legacy.resolve("installed.txt"), " " + Brand.VERSION + "\n");
        hash = Files.writeString(legacy.resolve("installed.sha256"), Install.hash(jar));
        rollback = Files.writeString(legacy.resolve("previous.jar"), "backup");
    }

    private boolean launch() {
        return new Update(jar, "game", "", "", (id, value) -> false).notice(Brand.VERSION) != null;
    }

    private void rollbackIntact() throws Exception {
        assertEquals(Install.hash(jar), Files.readString(hash));
        assertEquals("backup", Files.readString(rollback));
    }

    @Test void onlyAnotherJarWithOurNameAndIdTriggersTheReminder() throws Exception {
        Files.delete(version);
        var update = new Update(jar, "game", "", "", (id, value) -> false);
        mod("unrelated.jar", Brand.ID);
        mod(Brand.ID + "-addon.jar", Brand.ID + "-addon");
        mod(Brand.ID + ".jar.disabled", Brand.ID);
        Files.writeString(mods.resolve(Brand.ID + "-broken.jar"), "broken");
        assertNull(update.notice(Brand.VERSION));
        var old = mod(Brand.ID + "-mod.jar", Brand.ID);
        var before = Install.hash(old);
        String reminder = "You can delete the old " + Brand.NAME + " file in your mods folder.";
        assertEquals(reminder, update.notice(Brand.VERSION));
        Files.writeString(version, Brand.VERSION);
        assertEquals(Brand.NAME + " updated to " + Brand.VERSION + ".\n" + reminder, update.notice(Brand.VERSION));
        assertEquals(before, Install.hash(old));
        rollbackIntact();
    }

    @Test void aJarForAnotherGameVersionCanStayInTheSameFolder() throws Exception {
        Files.delete(version);
        var update = new Update(jar, "26.4.1", "", "", (id, value) ->
            id.equals("minecraft") && (value.equals("26.4.1") || value.equals("~26.4")));
        String name = Brand.ID + "-other.jar";
        for (String skipped : java.util.List.of("\"1.21.11\"", "[\"1.21.11\", \"1.21.10\"]", "false", "{}", "null")) {
            mod(name, Brand.ID, ",\"depends\":{\"minecraft\":" + skipped + "}");
            assertNull(update.notice(Brand.VERSION), skipped);
        }
        for (String fits : java.util.List.of("\"26.4.1\"", "\"~26.4\"", "[\"1.21.11\", \"~26.4\"]")) {
            mod(name, Brand.ID, ",\"depends\":{\"minecraft\":" + fits + "}");
            assertNotNull(update.notice(Brand.VERSION), fits);
        }
        mod(name, Brand.ID, ",\"depends\":{\"java\":\">=21\"}");
        assertNotNull(update.notice(Brand.VERSION));
    }

    @Test void noNetworkOrOptInNeededForOneReceiptCheck() {
        for (boolean configured : new boolean[]{true, false}) {
            var policy = new Update.Switch();
            var first = policy.plan(configured, "Off");
            assertTrue(first.receipt());
            assertFalse(first.check());
            assertTrue(launch());
            assertFalse(policy.plan(configured, "Off").receipt());
            var later = policy.plan(configured, "Ask first");
            assertFalse(later.receipt());
            assertEquals(configured, later.check());
            assertFalse(launch());
            if (configured) assertDoesNotThrow(() -> Files.writeString(version, Brand.VERSION));
        }
        var blank = new Update.Switch().plan(false, "When I quit");
        assertTrue(blank.receipt());
        assertFalse(blank.check());
    }

    @Test void oneLineAndRollbackFilesSurvive() throws Exception {
        assertTrue(launch());
        assertFalse(Files.exists(version));
        assertFalse(launch());
        rollbackIntact();
    }

    @Test void anOldProcessCannotConsumeTheNewJarsReceipt() throws Exception {
        Files.delete(version);
        Path receipt = Files.createDirectory(mods.resolve("." + Brand.ID + "-updates")).resolve("receipt");
        Files.writeString(receipt, Install.hash(jar));
        var update = new Update(jar, "game", "", "", (id, value) -> false);
        assertNull(update.notice("old"));
        assertTrue(Files.exists(receipt));
        assertEquals(Brand.NAME + " updated to " + Brand.VERSION + ".", update.notice(Brand.VERSION));
        assertFalse(launch());
    }

    @Test void bothReceiptsProduceOnlyOneLine() throws Exception {
        Path receipt = Files.createDirectory(mods.resolve("." + Brand.ID + "-updates")).resolve("receipt");
        Files.writeString(receipt, Install.hash(jar));
        assertTrue(launch());
        assertFalse(Files.exists(receipt));
        assertFalse(Files.exists(version));
        assertFalse(launch());
        rollbackIntact();
    }

    @Test void mismatchOrOversizedReceiptChangesNothing() throws Exception {
        String actual = Files.readString(hash);
        for (String value : new String[]{"0".repeat(64), actual + " ", ""}) {
            Files.writeString(hash, value);
            assertFalse(launch());
            assertEquals(value, Files.readString(hash));
            assertTrue(Files.exists(version));
        }
        Files.writeString(hash, actual);
        for (String value : new String[]{"another", Brand.VERSION + " ".repeat(129)}) {
            Files.writeString(version, value);
            assertFalse(launch());
            assertEquals(value, Files.readString(version));
            rollbackIntact();
        }
    }

    @Test void unreadableReceiptDoesNotStopTheNextCheck() throws Exception {
        Files.delete(version);
        Path folder = Files.createDirectories(mods.resolve("." + Brand.ID + "-updates/receipt"));
        Path marker = Files.writeString(folder.resolve("keep"), "unrelated");
        var plan = new Update.Switch().plan(true, "When I quit");
        assertTrue(plan.receipt());
        assertFalse(launch());
        assertTrue(plan.check());
        assertEquals("unrelated", Files.readString(marker));
    }

    @Test void linksAreNeverConsumed() throws Exception {
        for (Path path : new Path[]{version, hash, legacy}) {
            Path real = Files.move(path, path.resolveSibling("original"));
            Files.createSymbolicLink(path, real);
            assertFalse(launch());
            assertTrue(Files.isSymbolicLink(path));
            Files.delete(path);
            Files.move(real, path);
            assertTrue(Files.exists(version));
            rollbackIntact();
        }
    }
}
