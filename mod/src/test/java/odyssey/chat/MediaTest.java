package odyssey.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MediaTest {
    private static byte[] picture() throws java.io.IOException {
        var out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    @Test void burstsWaitBehindTheTwoDecodersAndAFailedRequestCanRetry(@TempDir Path path) throws Exception {
        var cache = new Media(path);
        var image = picture();
        var urls = new java.util.ArrayList<java.net.URI>();
        for (int i = 1; i <= 30; i++) {
            var uri = Media.allowed("https://cdn.discordapp.com/emojis/" + i + ".png");
            Files.write(path.resolve(Media.key(uri)), image);
            urls.add(uri);
        }
        var burst = urls.stream().map(uri -> cache.load(uri, 48)).toList();
        for (var pending : burst) assertEquals(48, pending.get(5, TimeUnit.SECONDS).timing().width());
        var failed = burst.getLast();
        failed.obtrudeException(new java.io.IOException());
        assertNotSame(failed, cache.load(urls.getLast(), 48));
    }

    @Test void savingKeepsTheOriginalBytesAndNeverFailsSilently(@TempDir Path path) throws Exception {
        var cache = new Media(path);
        var uri = Media.allowed("https://media.discordapp.net/attachments/1/2/large.png");
        var out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2500, 1200, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", out);
        Path file = path.resolve(Media.key(uri)), folder = path.resolve("kept");
        Files.write(file, out.toByteArray());
        assertEquals(1920, cache.load(uri, 1920).get(5, TimeUnit.SECONDS).timing().width());
        for (String name : List.of("large.png", "large-2.png")) {
            Path saved = cache.save(uri, folder, "../large.png").get(5, TimeUnit.SECONDS);
            assertEquals(folder.resolve(name), saved);
            assertArrayEquals(out.toByteArray(), Files.readAllBytes(saved));
        }
        for (var pair : java.util.Map.of("../../a b.PNG", "a_b.png", "x.exe", "x.exe.png", "...", "picture.png", "cat.jpeg", "cat.jpeg").entrySet()) assertEquals(pair.getValue(), Media.safe(pair.getKey()));
        for (String name : List.of("con.png", "AuX.gif", "nul.jpg", "PRN.jpg", "COM1.png", "lpt9.old.png")) {
            Path saved = cache.save(uri, folder, name).get(5, TimeUnit.SECONDS);
            assertEquals(folder.resolve("_" + name), saved);
            assertArrayEquals(out.toByteArray(), Files.readAllBytes(saved));
        }
        assertEquals("contact.png", Media.safe("contact.png"));
        var outside = java.net.URI.create("https://example.invalid/a.png");
        Files.write(path.resolve(Media.key(outside)), out.toByteArray());
        assertTrue(cache.save(outside, folder, "a.png").isCompletedExceptionally());
        Path blocked = Files.writeString(path.resolve("a file"), "");
        assertNotNull(cache.save(uri, blocked, "a.png").handle((saved, failure) -> failure).get(5, TimeUnit.SECONDS));
    }

    @Test void cacheIsLocalBoundedAndCdnOnly(@TempDir Path path) throws Exception {
        for (String url : List.of("http://cdn.discordapp.com/abc", "https://cdn.discordapp.com.evil/a", "https://cdn.discordapp.com@evil/a", "https://127.0.0.1/a"))
            assertNull(Media.allowed(url));
        assertThrows(java.io.IOException.class, () -> Film.decode(new byte[Media.LIMIT + 1], 48));
        assertThrows(java.io.IOException.class, () -> Film.decode(new byte[]{1, 2, 3}, 48));
        var uri = Media.allowed("https://media.discordapp.net/attachments/1/2/photo.png");
        byte[] image = picture();
        Files.write(path.resolve(Media.key(uri)), image);
        var cache = new Media(path);
        var first = cache.load(uri, 48);
        assertEquals(48, first.get(2, TimeUnit.SECONDS).timing().width());
        assertSame(first, cache.load(uri, 48));
        assertTrue(Media.EMOJI.matcher("<a:fish:12345>").matches());
        assertFalse(Media.EMOJI.matcher("<:fish:../x>").matches());
    }
}
