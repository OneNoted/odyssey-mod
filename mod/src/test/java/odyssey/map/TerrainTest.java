package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import odyssey.Screen;
import odyssey.preview.Preview.Stage;
import odyssey.preview.Scratch;
import odyssey.settings.Settings;
import org.junit.jupiter.api.Test;

final class TerrainTest {
    private final Path folder = Scratch.folder().resolve("land"), theirs = Scratch.folder();
    private final Map<String, byte[]> files = new HashMap<>();
    private final Map<String, int[]> pixels = new HashMap<>();
    private final List<String> asked = new ArrayList<>();
    private final Terrain.Picture west = picture("west", -2560, -6144, 1536, 1), middle = picture("middle", -1024, -6144, 2048, 2), above = picture("above", -1536, -6656, 1024, 3);
    private final List<Terrain.Picture> all = List.of(west, middle, above);

    TerrainTest() throws IOException {}

    private Terrain.Picture picture(String name, int x, int z, int wide, int seed) throws IOException {
        Random dice = new Random(seed);
        byte[] r = new byte[256], g = new byte[256], b = new byte[256];
        for (byte[] one : List.of(r, g, b)) dice.nextBytes(one);
        BufferedImage image = new BufferedImage(wide, 1024, BufferedImage.TYPE_BYTE_INDEXED, new IndexColorModel(8, 256, r, g, b, 0));
        int[] colors = new int[wide * 1024];
        for (int i = 0; i < colors.length; i++) {
            int px = i % wide, pz = i / wide, index = Math.sin(px / 90.0 + seed) + Math.cos(pz / 70.0) > .9 ? 0 : 1 + (px / 7 + pz / 5 + dice.nextInt(3)) % 100;
            image.getRaster().setSample(px, pz, 0, index);
            colors[i] = index == 0 ? 0 : 0xFF000000 | (b[index] & 255) << 16 | (g[index] & 255) << 8 | r[index] & 255;
        }
        var out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", out));
        files.put(name, out.toByteArray());
        pixels.put(name, colors);
        return new Terrain.Picture(name, x, z, wide, 1024, md5(out.toByteArray()));
    }

    private static String md5(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(bytes));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }

    private InputStream load(Terrain.Picture picture) {
        asked.add(picture.name());
        return new ByteArrayInputStream(files.get(picture.name()));
    }

    private static int[] tile(Terrain land, int level, int column, int row) throws IOException {
        ByteBuffer out = ByteBuffer.allocateDirect(Terrain.BYTES);
        land.read(level, column, row, out);
        int[] tile = new int[Terrain.SIDE * Terrain.SIDE];
        out.clear().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(tile);
        return tile;
    }

    private int at(Terrain.Picture picture, int x, int z) {
        boolean inside = x >= picture.x() && z >= picture.z() && x < picture.x() + picture.wide() && z < picture.z() + 1024;
        return inside ? pixels.get(picture.name())[(z - picture.z()) * picture.wide() + x - picture.x()] : 0;
    }

    @Test
    void everyPixelIsInItsPlaceAndTheSmallerLevelsAreItsMean() throws IOException {
        Terrain land = Terrain.build(folder, all, theirs, this::load, () -> true);
        for (int row = 0; row < 6; row++) for (int column = 0; column < 14; column++) {
            int[] tile = tile(land, 0, column, row);
            for (int i = 0; i < tile.length; i += 13) {
                int x = -2560 + column * 256 + (i & 255), z = -6656 + row * 256 + (i >> 8), top = at(above, x, z);
                assertEquals(top != 0 ? top : at(west, x, z) | at(middle, x, z), tile[i], "at " + x + ", " + z);
            }
        }
        for (int level = 1; level < 5; level++) {
            int[] big = tile(land, level, 0, 0), small = tile(land, level - 1, 1, 1);
            for (int i = 0; i < 128 * 128; i += 7) {
                int x = i & 127, z = i >> 7, at = z * 2 * 256 + x * 2;
                assertEquals(Terrain.mean(new int[] {small[at], small[at + 1], small[at + 256], small[at + 257]}), big[(z + 128) * 256 + x + 128], "level " + level);
            }
        }
        assertEquals(0x80102030, Terrain.mean(new int[] {0xFF102030, 0, 0xFF102030, 0}), "the edge fades without a dark rim");
        try (Stream<Path> left = Files.list(folder)) {
            assertEquals(1, left.count(), "only the finished file stays");
        }
    }

    @Test
    void aWrongPictureIsNeverShownAndTheGoodOnesAreNotLoadedAgain() throws IOException {
        byte[] wrong = files.get("middle").clone();
        wrong[900] ^= 1;
        assertThrows(IOException.class, () -> Terrain.build(folder, all, theirs, picture -> picture == middle ? new ByteArrayInputStream(wrong) : load(picture), () -> true));
        assertNull(Terrain.open(folder), "nothing is there before it is complete");
        Terrain.build(folder, all, theirs, this::load, () -> true);
        assertEquals(List.of("west", "middle", "above"), asked);
    }

    @Test
    void whatWynntilsHasIsNotLoaded() throws IOException {
        for (Terrain.Picture picture : List.of(west, middle)) Files.write(theirs.resolve(picture.md5() + ".png"), files.get(picture.name()));
        Files.writeString(theirs.resolve(above.md5() + ".png"), "damaged");
        Terrain.build(folder, all, theirs, this::load, () -> true);
        assertEquals(List.of("above"), asked);
        assertEquals("damaged", Files.readString(theirs.resolve(above.md5() + ".png")), "their files are only read");
    }

    @Test
    void theLandIsWantedOnlyOnWynncraftAndTurningItOffStopsTheDownload() {
        try {
            assertThrows(IOException.class, () -> Terrain.build(folder, all, theirs, this::load, asked::isEmpty));
            assertEquals(List.of("west"), asked);
            assertTrue(WorldMap.wantsLand(true));
            assertFalse(WorldMap.wantsLand(false));
            Settings.MAP_LAND.set(false);
            assertFalse(WorldMap.wantsLand(true));
        } finally {
            Settings.MAP_LAND.set(true);
        }
    }

    @Test
    void theMapSaysWhenItsLandIsOffAndTurnsItOn() {
        try {
            Stage stage = Screen.stage(2, true);
            stage.map(0, 0, -99);
            assertThrows(IllegalArgumentException.class, () -> stage.hover("Turn on"));
            Settings.MAP_LAND.set(false);
            stage.press("Turn on");
            assertTrue(Settings.MAP_LAND.get());
            assertThrows(IllegalArgumentException.class, () -> stage.hover("Turn on"));
        } finally {
            Settings.MAP_LAND.set(true);
        }
    }
}
