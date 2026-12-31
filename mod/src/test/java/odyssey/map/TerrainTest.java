package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import odyssey.preview.Scratch;
import odyssey.settings.Settings;
import org.junit.jupiter.api.Test;

final class TerrainTest {
    private final Path folder = Scratch.folder().resolve("land"), theirs = Scratch.folder();
    private final Map<String, byte[]> files = new HashMap<>();
    private final Map<String, int[]> pixels = new HashMap<>();
    private final List<String> asked = new ArrayList<>();
    private final Terrain.Picture above = picture("above", -1536, -6656, 1024, 1024, 1), west = picture("west", -2560, -6144, 1536, 1024, 2), middle = picture("middle", -1024, -6144, 2048, 1024, 3);
    private final List<Terrain.Picture> all = List.of(west, middle, above);

    TerrainTest() throws IOException {}

    private Terrain.Picture picture(String name, int x, int z, int wide, int tall, int seed) throws IOException {
        Random dice = new Random(seed);
        byte[] r = new byte[256], g = new byte[256], b = new byte[256];
        for (byte[] one : List.of(r, g, b)) dice.nextBytes(one);
        BufferedImage image = new BufferedImage(wide, tall, BufferedImage.TYPE_BYTE_INDEXED, new IndexColorModel(8, 256, r, g, b, 0));
        int[] colors = new int[wide * tall];
        for (int i = 0; i < colors.length; i++) {
            int px = i % wide, pz = i / wide, index = Math.sin(px / 90.0 + seed) + Math.cos(pz / 70.0) > .9 ? 0 : 1 + (px / 7 + pz / 5 + dice.nextInt(3)) % 100;
            image.getRaster().setSample(px, pz, 0, index);
            colors[i] = index == 0 ? 0 : 0xFF000000 | (b[index] & 255) << 16 | (g[index] & 255) << 8 | r[index] & 255;
        }
        var out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", out));
        files.put(name, out.toByteArray());
        pixels.put(name, colors);
        return new Terrain.Picture(name, x, z, wide, tall, md5(out.toByteArray()), out.size());
    }

    private static String md5(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }

    private Terrain.Answer whole(Terrain.Picture picture, long from) {
        asked.add(picture.name() + " from " + from);
        return new Terrain.Answer(new ByteArrayInputStream(files.get(picture.name()), (int) from, files.get(picture.name()).length - (int) from), from > 0);
    }

    private static int[] tile(Terrain land, int level, int column, int row) throws IOException {
        ByteBuffer out = ByteBuffer.allocateDirect(Source.BYTES);
        land.read(level, column, row, out);
        int[] tile = new int[Source.SIDE * Source.SIDE];
        out.clear().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(tile);
        return tile;
    }

    private int at(Terrain.Picture picture, int x, int z) {
        return x < picture.x() || z < picture.z() || x >= picture.x() + picture.wide() || z >= picture.z() + picture.tall() ? 0 : pixels.get(picture.name())[(z - picture.z()) * picture.wide() + x - picture.x()];
    }

    private void right(Terrain land) throws IOException {
        assertTrue(land.whole());
        for (int row = 0; row < 6; row++) for (int column = 0; column < 14; column++) {
            int[] tile = tile(land, 0, column, row);
            for (int i = 0; i < tile.length; i += 13) {
                int x = -2560 + column * 256 + (i & 255), z = -6656 + row * 256 + (i >> 8), top = at(above, x, z), below = at(west, x, z) | at(middle, x, z);
                assertEquals(top != 0 ? top : below, tile[i], "at " + x + ", " + z);
            }
        }
    }

    @Test
    void everyPixelIsInItsPlaceWhateverComesFirst() throws IOException {
        for (List<Terrain.Picture> order : List.of(all, List.of(above, middle, west))) {
            Terrain land = new Terrain(folder.resolve("in" + order.getFirst().name()), order);
            assertFalse(land.whole());
            land.gather(theirs, this::whole, () -> true);
            right(land);
        }
    }

    @Test
    void theHalvedLevelsAreTheMeanOfTheLevelBelow() throws IOException {
        Terrain land = new Terrain(folder, all);
        land.gather(theirs, this::whole, () -> true);
        for (int level = 1; level < 5; level++) {
            int[] big = tile(land, level, 0, 0), small = tile(land, level - 1, 1, 1);
            for (int i = 0; i < 128 * 128; i += 7) {
                int x = i & 127, z = i >> 7, at = z * 2 * 256 + x * 2;
                assertEquals(Terrain.mean(new int[] {small[at], small[at + 1], small[at + 256], small[at + 257]}), big[(z + 128) * 256 + x + 128], "level " + level);
            }
        }
        assertEquals(0xFF808080, Terrain.mean(new int[] {0xFF808080, 0xFF808080, 0xFF808080, 0xFF808080}));
        assertEquals(0x80102030, Terrain.mean(new int[] {0xFF102030, 0, 0xFF102030, 0}), "the edge fades without a dark rim");
    }

    @Test
    void aCutDownloadGoesOnWhereItStoppedAndTheRestIsNotLoadedTwice() throws IOException {
        Terrain land = new Terrain(folder, all);
        assertThrows(IOException.class, () -> land.gather(theirs, (picture, from) -> {
            Terrain.Answer answer = whole(picture, from);
            return picture == middle ? new Terrain.Answer(new ByteArrayInputStream(answer.body().readNBytes(5000)), false) : answer;
        }, () -> true));
        assertTrue(land.has(Terrain.GRID.tile(0, 0, 2)));
        assertFalse(land.whole());
        Terrain later = new Terrain(folder, all);
        assertTrue(later.has(Terrain.GRID.tile(0, 0, 2)), "what was there is there after a restart");
        later.gather(theirs, this::whole, () -> true);
        later.tidy();
        assertEquals(List.of("west from 0", "middle from 0", "middle from 5000", "above from 0"), asked);
        right(later);
        try (Stream<Path> left = Files.list(folder)) {
            assertEquals(0, left.filter(one -> one.toString().endsWith(".part")).count());
        }
        asked.clear();
        new Terrain(folder, all).gather(theirs, this::whole, () -> true);
        assertEquals(List.of(), asked);
    }

    @Test
    void aServerThatStartsOverIsFine() throws IOException {
        Terrain land = new Terrain(folder, all);
        assertThrows(IOException.class, () -> land.gather(theirs, (picture, from) -> new Terrain.Answer(new ByteArrayInputStream(files.get(picture.name()), 0, 3000), false), () -> true));
        land.gather(theirs, (picture, from) -> new Terrain.Answer(new ByteArrayInputStream(files.get(picture.name())), false), () -> true);
        right(land);
    }

    @Test
    void aWrongPictureIsNeverShown() throws IOException {
        Terrain land = new Terrain(folder, all);
        for (int longer : new int[] {0, 500}) {
            byte[] wrong = java.util.Arrays.copyOf(files.get("west"), files.get("west").length + longer);
            wrong[wrong.length / 2] ^= 1;
            assertThrows(IOException.class, () -> land.gather(theirs, (picture, from) -> new Terrain.Answer(new ByteArrayInputStream(wrong, (int) from, wrong.length - (int) from), from > 0), () -> true));
            assertFalse(land.has(Terrain.GRID.tile(0, 0, 2)));
        }
        land.gather(theirs, this::whole, () -> true);
        right(land);
    }

    @Test
    void whatWynntilsHasIsNotLoadedAgain() throws IOException {
        for (Terrain.Picture picture : all) Files.write(theirs.resolve(picture.md5() + ".png"), files.get(picture.name()));
        byte[] damaged = files.get("above").clone();
        damaged[900] ^= 1;
        Files.write(theirs.resolve(above.md5() + ".png"), damaged);
        Terrain land = new Terrain(folder, all);
        land.gather(theirs, this::whole, () -> true);
        assertEquals(List.of("above from 0"), asked);
        assertEquals(md5(damaged), md5(Files.readAllBytes(theirs.resolve(above.md5() + ".png"))), "their file is only read");
        right(land);
    }

    @Test
    void twoGamesDoTheWorkOnce() throws Exception {
        Terrain one = new Terrain(folder, all), two = new Terrain(folder, all);
        one.gather(theirs, this::whole, () -> true);
        two.gather(theirs, this::whole, () -> true);
        assertEquals(3, asked.size());
        right(two);
    }

    @Test
    void ourOwnLandOnlyFillsWhatThePictureLeavesOpen() throws IOException {
        Terrain land = new Terrain(folder, all);
        land.gather(theirs, this::whole, () -> true);
        int[] palette = new int[256];
        java.util.Arrays.fill(palette, 4, 256, 0xFF112233);
        Painted own = new Painted(Scratch.folder().resolve("painted.bin"), palette);
        byte[] colors = new byte[256];
        java.util.Arrays.fill(colors, (byte) 5);
        for (int z = -384; z < -352; z++) for (int x = -160; x < -128; x++) own.paint(x, z, colors, new short[256], new byte[256]);
        Ground ground = new Ground(() -> land, () -> own), bare = new Ground(() -> null, () -> own);
        for (int level = 0; level < 5; level++) {
            int column = 0, row = 2 >> level, filled = 0;
            ByteBuffer mixed = ByteBuffer.allocateDirect(Source.BYTES).order(ByteOrder.LITTLE_ENDIAN), alone = ByteBuffer.allocateDirect(Source.BYTES).order(ByteOrder.LITTLE_ENDIAN);
            assertTrue(bare.has(Terrain.GRID.tile(level, column, row)), "level " + level);
            ground.read(level, column, row, mixed);
            bare.read(level, column, row, alone);
            int[] real = tile(land, level, column, row);
            for (int i = 0; i < real.length; i++) {
                if (real[i] >>> 24 == 255) assertEquals(real[i], mixed.getInt(i * 4));
                if (real[i] >>> 24 == 0) assertEquals(alone.getInt(i * 4), mixed.getInt(i * 4));
                if (alone.getInt(i * 4) >>> 24 != 0) filled++;
            }
            assertEquals(Math.min(65536, 512 * 512 >> 2 * level), filled, 100, "level " + level + " keeps the painted land in its place");
        }
    }

    @Test
    void theStartNeverWaitsForAnybody() throws Exception {
        var held = new CountDownLatch(1);
        var free = new CountDownLatch(1);
        Thread opening = Thread.ofPlatform().daemon().start(() -> {
            synchronized (Terrain.class) {
                held.countDown();
                await(free);
            }
        });
        assertTrue(held.await(10, TimeUnit.SECONDS));
        var ran = new CountDownLatch(1);
        var client = CompletableFuture.supplyAsync(() -> Terrain.begin(() -> {
            ran.countDown();
            await(free);
            return false;
        }));
        assertTrue(client.get(5, TimeUnit.SECONDS), "it started while another thread was still opening the file");
        assertTrue(ran.await(5, TimeUnit.SECONDS));
        assertFalse(Terrain.begin(() -> true), "and only once");
        free.countDown();
        opening.join();
        for (int i = 0; i < 500 && !Terrain.begin(() -> false); i++) Thread.sleep(10);
        assertFalse(client.isCompletedExceptionally(), "what was turned off can start again");
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(20, TimeUnit.SECONDS));
        } catch (InterruptedException stopped) {
            throw new IllegalStateException(stopped);
        }
    }

    @Test
    void aDownloadKeepsNobodyElseWaiting() throws IOException {
        Terrain one = new Terrain(folder, all), two = new Terrain(folder, all);
        one.gather(theirs, (picture, from) -> {
            try (var lock = FileChannel.open(folder.resolve("land.lock"), StandardOpenOption.WRITE); var free = lock.tryLock()) {
                assertNotNull(free, "the file is free while " + picture.name() + " loads");
            }
            if (picture == middle) {
                assertFalse(two.gather(theirs, this::whole, () -> true), "the other game leaves this one to us");
                assertTrue(two.has(Terrain.GRID.tile(0, 4, 0)), "and takes the next");
            }
            return whole(picture, from);
        }, () -> true);
        assertEquals(List.of("west from 0", "above from 0", "middle from 0"), asked);
        assertTrue(two.gather(theirs, this::whole, () -> true));
        right(one);
        right(two);
    }

    @Test
    void turningItOffStopsTheDownloadAndTurningItOnGoesOn() throws IOException {
        Terrain land = new Terrain(folder, all);
        int[] steps = {0};
        assertThrows(IOException.class, () -> land.gather(theirs, this::whole, () -> steps[0]++ < 1));
        assertFalse(land.has(Terrain.GRID.tile(0, 0, 2)));
        assertTrue(land.gather(theirs, this::whole, () -> true));
        assertTrue(asked.get(1).startsWith("west from ") && !asked.get(1).equals("west from 0"), asked.toString());
        right(land);
    }

    @Test
    void theLandIsWantedAsSoonAsBothSettingsAreOn() {
        try {
            Settings.MAP.set(false);
            assertFalse(WorldMap.wantsLand(true));
            Settings.MAP.set(true);
            Settings.MAP_LAND.set(false);
            assertFalse(WorldMap.wantsLand(true));
            Settings.MAP_LAND.set(true);
            assertTrue(WorldMap.wantsLand(true));
            assertFalse(WorldMap.wantsLand(false), "only on Wynncraft");
        } finally {
            Settings.MAP.set(true);
            Settings.MAP_LAND.set(true);
        }
    }
}
