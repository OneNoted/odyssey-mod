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

    @Test
    void anUnknownFaceIsAskedForOnceAndNotOnEveryFrame(@TempDir Path folder) throws Exception {
        Portraits portraits = new Portraits(folder.resolve("heads.txt"), null, "test", NOBODY);
        assertTrue(portraits.due("nobody", 0));
        portraits.ask("nobody", null, 0);
        assertEquals(false, portraits.due("nobody", 4_000_000_000L));
        assertTrue(portraits.due("nobody", 5_000_000_000L));
        assertNull(portraits.next());
    }

    @Test
    void aStalledDownloadLetsTheNextFaceThrough(@TempDir Path folder) throws Exception {
        String stuck = "cd".repeat(30);
        var skin = new java.io.ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB), "png", skin);
        var gate = new java.util.concurrent.CountDownLatch(1);
        Portraits portraits = new Portraits(folder.resolve("heads.txt"), null, "test", name -> name.equals(stuck) ? new java.io.InputStream() {
            @Override
            public int read() throws java.io.IOException {
                try {
                    gate.await();
                } catch (InterruptedException stopped) {
                    throw new java.io.IOException(stopped);
                }
                throw new java.io.IOException("closed");
            }

            @Override
            public void close() { gate.countDown(); }
        } : new java.io.ByteArrayInputStream(skin.toByteArray()), java.time.Duration.ofMillis(100), NOBODY, java.time.Clock.systemUTC(), Search.GAP, Search.PAUSE, System::nanoTime);
        portraits.ask("stuck", textures("http://textures.minecraft.net/texture/" + stuck), 0);
        portraits.ask("next", textures("http://textures.minecraft.net/texture/" + SKIN), 0);
        assertEquals("next", wait(portraits).account());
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

    @Test
    void aFailurePausesEveryLookupAndLongerEachTime(@TempDir Path folder) throws Exception {
        Mojang mojang = new Mojang();
        mojang.down = true;
        Portraits portraits = faces(folder, mojang, 100, 1, 150);
        for (String account : new String[] {"a", "b", "c"}) portraits.ask(account, null, 0);
        Thread.sleep(150);
        watch(portraits, 700, "a", "b", "c");
        assertEquals(java.util.List.of("a", "b", "c"), mojang.asked.subList(0, 3), "The others get their turn before anyone is asked for again");
        assertTrue(mojang.times.get(1) - mojang.times.get(0) >= 149_000_000);
        assertTrue(mojang.times.get(2) - mojang.times.get(1) >= 299_000_000, "The second pause is longer");
        assertNull(portraits.next(), "The plain square stays");
    }

    @Test
    void whenMojangDoesNotAnswerOnceTheFacesComeAfterReopening() throws Exception {
        java.util.concurrent.atomic.AtomicLong time = new java.util.concurrent.atomic.AtomicLong(1_000_000_000_000L);
        Mojang mojang = new Mojang();
        mojang.down = true;
        java.util.Queue<String> found = new java.util.concurrent.ConcurrentLinkedQueue<>();
        Search search = new Search(mojang, Search.GAP, Search.PAUSE, time::get, (account, textures) -> found.add(account));
        java.util.Set<String> home = java.util.Set.of("a", "b");
        java.util.function.IntConsumer open = seconds -> {
            for (int i = 0; i < seconds * 10; i++) {
                search.seen(i % 2 == 0 ? java.util.Set.copyOf(home) : new java.util.HashSet<>(home));
                time.addAndGet(100_000_000);
                try {
                    Thread.sleep(2);
                } catch (InterruptedException stopped) {
                    throw new AssertionError(stopped);
                }
            }
        };
        search.want("a");
        search.want("b");
        open.accept(20);
        assertEquals(1, mojang.asked.size(), "After one failure everything waits");
        time.addAndGet(60_000_000_000L);
        mojang.down = false;
        open.accept(3);
        assertEquals(java.util.Set.of("a", "b"), new java.util.HashSet<>(found), "A minute later both have a face");
        assertEquals(3, mojang.asked.size());

        Mojang longer = new Mojang();
        longer.down = true;
        Search tired = new Search(longer, Search.GAP, Search.PAUSE, time::get, (account, textures) -> found.add(account));
        for (int i = 0; i < 4; i++) {
            time.addAndGet(600_000_000_000L);
            tired.failed("a");
        }
        found.clear();
        longer.down = false;
        time.addAndGet(29_000_000_000L);
        tired.seen(home);
        Thread.sleep(30);
        assertEquals(0, longer.asked.size(), "Reopening never asks sooner than the shortest pause");
        time.addAndGet(2_000_000_000L);
        tired.seen(java.util.Set.copyOf(new java.util.ArrayList<>(home)));
        Thread.sleep(50);
        assertEquals(java.util.List.of("a"), java.util.List.copyOf(found), "But not later either, even after many failures");
    }

    @Test
    void aStalledSkinServerNeverHoldsBackAFaceWeAlreadyHave(@TempDir Path folder) throws Exception {
        Files.writeString(folder.resolve("heads.txt"), "known " + SKIN + " " + Base64.getEncoder().encodeToString(new byte[256]) + " 100\n");
        var never = new java.util.concurrent.CountDownLatch(1);
        Portraits portraits = new Portraits(folder.resolve("heads.txt"), null, "test", name -> {
            never.await();
            return null;
        }, java.time.Duration.ofSeconds(30), NOBODY, java.time.Clock.systemUTC(), Search.GAP, Search.PAUSE, System::nanoTime);
        for (int i = 0; i < 5; i++) portraits.ask("new" + i, textures("http://textures.minecraft.net/texture/" + "ef".repeat(30)), 0);
        portraits.ask("known", null, 0);
        assertEquals("known", wait(portraits).account());
    }

    @Test
    void aTextureServerThatStaysDownIsAskedLessAndLess(@TempDir Path folder) throws Exception {
        Mojang mojang = new Mojang();
        Portraits portraits = new Portraits(folder.resolve("heads.txt"), null, "test", name -> { throw new java.io.IOException("down"); }, java.time.Duration.ofSeconds(1), mojang, java.time.Clock.systemUTC(), java.time.Duration.ofMillis(1), java.time.Duration.ofMillis(100), System::nanoTime);
        portraits.ask("a", null, 0);
        watch(portraits, 1000, "a");
        assertTrue(mojang.times.size() >= 3);
        assertTrue(mojang.times.get(1) - mojang.times.get(0) >= 99_000_000);
        assertTrue(mojang.times.get(2) - mojang.times.get(1) >= 199_000_000, "A lookup that worked doesn't shorten the pause while no skin arrives");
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
    void aSecondDownloadForTheSamePersonIsSkippedWhileOneRuns(@TempDir Path folder) throws Exception {
        Slow host = new Slow();
        Portraits portraits = slow(folder, NOBODY, host);
        portraits.ask("one", textures("http://textures.minecraft.net/texture/" + SKIN), 0);
        for (int i = 0; i < 200 && host.opened.isEmpty(); i++) Thread.sleep(5);
        portraits.ask("one", textures("http://textures.minecraft.net/texture/" + "cd".repeat(30)), 6_000_000_000L);
        Thread.sleep(100);
        host.gate.countDown();
        assertTrue(wait(portraits) != null);
        assertEquals(java.util.List.of(SKIN), host.opened);
    }

    @Test
    void newFacesOnScreenGetInWhenTheQueueIsFull() throws Exception {
        java.util.concurrent.atomic.AtomicLong time = new java.util.concurrent.atomic.AtomicLong(1_000_000_000_000L);
        Mojang mojang = new Mojang();
        Search search = new Search(mojang, Search.GAP, Search.PAUSE, time::get, (account, textures) -> {});
        for (int i = 0; i < 512; i++) search.want("gone" + i);
        search.want("new");
        time.addAndGet(1_000_000_000L);
        for (int i = 0; i < 200 && !mojang.asked.contains("new"); i++) {
            search.seen(new java.util.HashSet<>(java.util.Set.of("new")));
            Thread.sleep(5);
        }
        assertTrue(mojang.asked.contains("new"));
    }

    @Test
    void someoneWithoutTheirOwnSkinIsNotAskedForAgainAndAgain(@TempDir Path folder) throws Exception {
        Mojang mojang = new Mojang();
        Portraits portraits = faces(folder, mojang, 100, 1, 1000);
        for (int i = 0; i < 4; i++) {
            portraits.ask("plain", null, i * 6_000_000_000L);
            watch(portraits, 80, "plain");
        }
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
    void aFileFromBeforeStillWorksAndCountsAsOld(@TempDir Path folder) throws Exception {
        Mojang mojang = new Mojang();
        Files.writeString(folder.resolve("heads.txt"), "a " + SKIN + " " + Base64.getEncoder().encodeToString(new byte[256]) + "\n");
        Portraits portraits = faces(folder, mojang, 100, 1, 1000);
        portraits.ask("a", null, 0);
        assertTrue(wait(portraits) != null);
        watch(portraits, 100, "a");
        assertEquals(1, mojang.asked.size());
    }

    @Test
    void noTestCanReachTheOutsideWorld() {
        for (String host : new String[] {"textures.minecraft.net", "sessionserver.mojang.com", "api.minecraftservices.com"})
            org.junit.jupiter.api.Assertions.assertThrows(java.net.UnknownHostException.class, () -> java.net.InetAddress.getByName(host), host);
    }
}
