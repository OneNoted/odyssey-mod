package odyssey.shop;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class PortraitsTest {
    private static final Portraits.Lookup NOBODY = account -> { throw new AssertionError("Nobody may be looked up here: " + account); };
    private static final String SKIN = "ab".repeat(30);

    private static String textures(String url) { return Base64.getEncoder().encodeToString(("{\"textures\":{\"SKIN\":{\"url\":\"" + url + "\"}}}").getBytes(StandardCharsets.UTF_8)); }

    private static Portraits.Face wait(Portraits portraits) throws InterruptedException {
        for (int i = 0; i < 200; i++) {
            Portraits.Face face = portraits.next();
            if (face != null) return face;
            Thread.sleep(10);
        }
        return null;
    }

    @Test
    void onlyMojangsTextureHostIsEverUsed() {
        assertEquals(SKIN, Portraits.skin(textures("http://textures.minecraft.net/texture/" + SKIN)));
        for (String bad : new String[] {"http://evil.example/texture/" + SKIN, "http://textures.minecraft.net.evil/texture/" + SKIN, "http://textures.minecraft.net/texture/../x", "nonsense"}) assertNull(Portraits.skin(textures(bad)));
        assertNull(Portraits.skin("%%%"));
        assertNull(Portraits.skin(null));
    }

    @Test
    void theGamesOwnSkinFileIsUsedAndRemembered(@TempDir Path folder) throws Exception {
        BufferedImage skin = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 64; i++) skin.setRGB(8 + i % 8, 8 + i / 8, 0xFF336699);
        skin.setRGB(40, 8, 0xFFFFFFFF);
        Path held = folder.resolve("skins").resolve(Portraits.stored(SKIN)), book = folder.resolve("heads.txt");
        Files.createDirectories(held.getParent());
        ImageIO.write(skin, "png", held.toFile());
        Portraits first = new Portraits(book, folder.resolve("skins"), "test", NOBODY);
        first.ask("one", textures("http://textures.minecraft.net/texture/" + SKIN), 0);
        Portraits.Face face = wait(first);
        assertEquals(0xFFFFFFFF, face.dots()[0]);
        assertEquals(0xFF336699, face.dots()[1]);
        for (int i = 0; i < 200 && !Files.exists(book); i++) Thread.sleep(10);
        assertTrue(Files.exists(book));
        Portraits later = new Portraits(book, null, "test", NOBODY);
        later.ask("one", null, 0);
        assertArrayEquals(face.dots(), wait(later).dots());
    }

    private static final class Mojang implements Portraits.Lookup {
        final java.util.List<String> asked = new java.util.concurrent.CopyOnWriteArrayList<>();
        final java.util.List<Long> times = new java.util.concurrent.CopyOnWriteArrayList<>();
        volatile boolean down;

        @Override
        public String textures(String account) {
            asked.add(account);
            times.add(System.nanoTime());
            return down ? null : account.equals("plain") ? Base64.getEncoder().encodeToString("{\"textures\":{}}".getBytes(StandardCharsets.UTF_8)) : PortraitsTest.textures("http://textures.minecraft.net/texture/" + SKIN);
        }
    }

    private static Portraits faces(Path folder, Mojang mojang, int day, long gap, long pause) throws Exception {
        var skin = new java.io.ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB), "png", skin);
        var clock = java.time.Clock.fixed(java.time.Instant.EPOCH.plus(java.time.Duration.ofDays(day)), java.time.ZoneOffset.UTC);
        return new Portraits(folder.resolve("heads.txt"), null, "test", name -> new java.io.ByteArrayInputStream(skin.toByteArray()), java.time.Duration.ofSeconds(1), mojang, clock, java.time.Duration.ofMillis(gap), java.time.Duration.ofMillis(pause), System::nanoTime);
    }

    private static void watch(Portraits portraits, int millis, String... visible) throws InterruptedException {
        java.util.Set<String> all = java.util.Set.of(visible);
        for (int i = 0; i < millis / 10; i++) {
            portraits.seen(all);
            Thread.sleep(10);
        }
    }

    @Test
    void onlyFacesOnScreenAreLookedUpOneAfterTheOther(@TempDir Path folder) throws Exception {
        Mojang mojang = new Mojang();
        Portraits portraits = faces(folder, mojang, 100, 40, 1000);
        for (String account : new String[] {"a", "b", "c", "far"}) portraits.ask(account, null, 0);
        Thread.sleep(150);
        assertEquals(0, mojang.asked.size(), "Nothing is looked up while no screen shows it");
        watch(portraits, 400, "a", "b", "c");
        assertEquals(java.util.List.of("a", "b", "c"), mojang.asked);
        for (int i = 1; i < 3; i++) assertTrue(mojang.times.get(i) - mojang.times.get(i - 1) >= 39_000_000, "They are asked for too quickly");
        for (int i = 0; i < 3; i++) assertTrue(wait(portraits) != null);
        watch(portraits, 200, "far");
        assertEquals("far", mojang.asked.getLast());
    }

    private static final class Slow implements Portraits.Host {
        final java.util.List<String> opened = new java.util.concurrent.CopyOnWriteArrayList<>();
        final java.util.concurrent.CountDownLatch gate = new java.util.concurrent.CountDownLatch(1);

        @Override
        public java.io.InputStream open(String skin) throws java.io.IOException, InterruptedException {
            opened.add(skin);
            gate.await();
            var png = new java.io.ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB), "png", png);
            return new java.io.ByteArrayInputStream(png.toByteArray());
        }
    }

    private static Portraits slow(Path folder, Portraits.Lookup lookup, Slow host) {
        return new Portraits(folder.resolve("heads.txt"), null, "test", host, java.time.Duration.ofSeconds(5), lookup, java.time.Clock.systemUTC(), java.time.Duration.ofMillis(1), Search.PAUSE, System::nanoTime);
    }

    @Test
    void nothingStartsAnymoreOnceHomeIsClosed(@TempDir Path folder) throws Exception {
        Mojang mojang = new Mojang();
        Slow host = new Slow();
        Portraits portraits = slow(folder, mojang, host);
        String[] home = new String[12];
        for (int i = 0; i < home.length; i++) portraits.ask(home[i] = "face" + i, null, 0);
        watch(portraits, 300, home);
        assertEquals(1, host.opened.size(), "One person at a time");
        Thread.sleep(600);
        host.gate.countDown();
        assertTrue(wait(portraits) != null, "The one under way still arrives");
        Thread.sleep(200);
        assertEquals(1, host.opened.size());
        assertEquals(1, mojang.asked.size());
    }

    @Test
    void aFaceIsKeptForAWeekThenAskedForAgainWhileTheOldOneShows(@TempDir Path folder) throws Exception {
        Mojang mojang = new Mojang();
        Path book = folder.resolve("heads.txt");
        Portraits first = faces(folder, mojang, 100, 1, 1000);
        first.ask("a", null, 0);
        watch(first, 100, "a");
        assertTrue(wait(first) != null);
        for (int i = 0; i < 200 && !Files.exists(book); i++) Thread.sleep(10);
        assertTrue(Files.readString(book).strip().endsWith(" 100"));
        for (int day : new int[] {100, 106}) {
            Portraits later = faces(folder, mojang, day, 1, 1000);
            later.ask("a", null, 0);
            assertTrue(wait(later) != null);
            watch(later, 100, "a");
            assertEquals(1, mojang.asked.size(), "Day " + day);
        }
        Portraits old = faces(folder, mojang, 107, 1, 1000);
        old.ask("a", null, 0);
        assertTrue(wait(old) != null, "The old face shows at once");
        watch(old, 150, "a");
        assertEquals(2, mojang.asked.size());
        for (int i = 0; i < 200 && !Files.readString(book).strip().endsWith(" 107"); i++) Thread.sleep(10);
        assertTrue(Files.readString(book).strip().endsWith(" 107"));
    }

    @Test
    void noTestCanReachTheOutsideWorld() {
        for (String host : new String[] {"textures.minecraft.net", "sessionserver.mojang.com", "api.minecraftservices.com"})
            org.junit.jupiter.api.Assertions.assertThrows(java.net.UnknownHostException.class, () -> java.net.InetAddress.getByName(host), host);
    }
}
