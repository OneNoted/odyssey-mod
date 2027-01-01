package odyssey.report;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class EvidenceTest {
    @TempDir Path folder;

    private static String clean(String text) { return Evidence.clean(text, "C:\\Users\\Wren Smith", false); }

    @Test
    void chatIsLeftOutWithItsSecondLinesAndNothingElseIs() {
        assertEquals("[14:00:00] [main/INFO]: Loading sodium@0.6.1+mc26\n[14:00:03] [Render thread/ERROR]: Broken\njava.lang.Error: no\n\tat a.b(C.java:1)", clean("""
            [14:00:00] [main/INFO]: Loading sodium@0.6.1+mc26
            [14:00:01] [Render thread/INFO]: [System] [CHAT] Brannoc whispers: a secret
            that has a second line
            [01Jan2027 14:00:02.120] [Render thread/INFO]: [CHAT/PRIVATE] another one
            [14:00:03] [Render thread/ERROR]: Broken
            java.lang.Error: no
            	at a.b(C.java:1)""".replace("\n", "\r\n")));
    }

    @Test
    void namesOfFoldersTokensAndAddressesAreRemoved() {
        assertEquals("at ~\\game and ~/game", clean("at C:\\Users\\Wren Smith\\game and C:/Users/Wren Smith/game"));
        assertEquals("~/mods, ~\\mods", clean("/HOME/wren/mods, D:\\Users\\other\\mods"));
        assertEquals("Authorization: Bearer [removed]", clean("Authorization: Bearer abc.def"));
        assertEquals("--accessToken=[removed] token: \"[removed]\"", clean("--accessToken=abc token: \"xyz\""));
        assertEquals("java_command: a.Main --username Wren --accessToken [removed] --uuid 1", clean("java_command: a.Main --username Wren --accessToken 0f3c9a --uuid 1"));
        assertEquals("-Dauth.session.key=[removed] -Xmx4G", clean("-Dauth.session.key=0f3c9a -Xmx4G"));
        assertEquals("PATH=x\nUSERNAME=[removed]\nOS=y", clean("PATH=x\nUSERNAME=Wren Smith\nOS=y"));
        assertEquals("/tmp/hsperfdata/12", clean("/tmp/hsperfdata_wren/12"));
        assertEquals("(Session ID is [removed]", clean("(Session ID is token:1:2)"));
        assertEquals("got [removed] from [removed]", clean("got eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.c2ln from wren@example.org"));
    }

    @Test
    void aHugeLogKeepsItsStartAndItsEnd() throws IOException {
        Path log = folder.resolve("latest.log");
        Files.writeString(log, "[14:00:00] start\n" + "[14:00:01] middle\n".repeat(200_000) + "[14:00:02] end");
        String kept = new String(Evidence.read(log, null), StandardCharsets.UTF_8);
        assertTrue(kept.startsWith("[14:00:00] start") && kept.endsWith("[14:00:02] end") && kept.contains("\n[...]\n"));
        assertTrue(kept.length() <= Evidence.START + Evidence.LAST + 10);
        Files.writeString(log, "[14:00:00] [CHAT] hello\n" + "a private line\n".repeat(200_000) + "[14:00:02] end");
        assertEquals("\n[...]\n[14:00:02] end", new String(Evidence.read(log, null), StandardCharsets.UTF_8), "a cut inside a message shows none of it");
        Files.writeString(log, "short");
        assertArrayEquals("short".getBytes(StandardCharsets.UTF_8), Evidence.read(log, null));
    }

    @Test
    void theNewestCrashIsFoundInBothFolders() throws IOException {
        assertNull(Evidence.crash(folder));
        Path reports = Files.createDirectories(folder.resolve("crash-reports")), old = Files.writeString(reports.resolve("crash-2026-12-30_10.00.00-client.txt"), "old"), java = Files.writeString(folder.resolve("hs_err_pid12.log"), "new");
        Files.writeString(folder.resolve("options.txt"), "no");
        Files.setLastModifiedTime(old, FileTime.fromMillis(1000));
        Files.setLastModifiedTime(java, FileTime.fromMillis(2000));
        assertEquals(java, Evidence.crash(folder));
        Files.setLastModifiedTime(old, FileTime.fromMillis(3000));
        assertEquals(old, Evidence.crash(folder));
        assertFalse(Evidence.crash(folder).endsWith("options.txt"));
    }
}
