package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import odyssey.map.Painted;
import odyssey.map.Pins;
import odyssey.map.Source;
import odyssey.map.Worker;
import odyssey.preview.Scratch;
import org.junit.jupiter.api.Test;

final class MapTest {
    private static final int GRASS = 1, SAND = 2, WATER = 12;
    private final Path folder;

    private static int[] palette() {
        int[] colors = new int[256];
        for (int i = 4; i < 256; i++) colors[i] = 0xFF000000 | (i >> 2) * 4 << 8 | (i & 3) * 80;
        return colors;
    }

    private static void fill(Painted land, int cx, int cz, int color, int height, int depth) {
        byte[] colors = new byte[256], depths = new byte[256];
        short[] tops = new short[256];
        Arrays.fill(colors, (byte) color);
        Arrays.fill(depths, (byte) depth);
        Arrays.fill(tops, (short) height);
        land.paint(cx, cz, colors, tops, depths);
    }

    private static int at(Painted land, int level, int x, int z) {
        ByteBuffer out = ByteBuffer.allocateDirect(Source.BYTES);
        int px = x - Painted.GRID.left() >> level, pz = z - Painted.GRID.top() >> level;
        land.read(level, px >> 8, pz >> 8, out);
        return out.order(ByteOrder.LITTLE_ENDIAN).getInt(((pz & 255) << 8 | px & 255) * 4);
    }

    private static int shade(int color) { return (color & 255) / 80; }

    MapTest() throws IOException { folder = Scratch.folder(); }

    @Test
    void landIsPaintedShadedHalvedAndKept() throws IOException {
        Path file = folder.resolve("painted.bin");
        Painted land = new Painted(file, palette());
        for (int cz = -106; cz < -92; cz++) for (int cx = -56; cx < -42; cx++) fill(land, cx, cz, cx == -56 ? SAND : GRASS, 64 + cz + 106, 0);
        assertEquals(SAND * 4, at(land, 0, -56 * 16 + 15, -99 * 16 + 8) >> 8 & 255, "every column keeps its own colour");
        int x = -49 * 16 + 8, z = -99 * 16;
        assertEquals(GRASS * 4, at(land, 0, x, z + 8) >> 8 & 255, "the colour of the top block");
        assertEquals(1, shade(at(land, 0, x, z + 8)), "flat land is neither lit nor dark");
        assertEquals(2, shade(at(land, 0, x, z)), "a step up is lit");
        assertEquals(255, at(land, 0, x, z + 8) >>> 24, "land inside is solid");
        assertTrue((at(land, 0, -56 * 16, z + 8) >>> 24) < 16, "land fades out at its edge");
        assertEquals(0, at(land, 0, -30 * 16, z), "land nobody saw is empty");
        assertEquals(GRASS * 4, at(land, 3, x, z + 8) >> 8 & 255, "smaller pictures keep the colour");
        assertTrue(at(land, 4, x, z + 8) >>> 24 > 0, "the smallest picture has it too");
        Painted again = new Painted(file, palette());
        assertEquals(at(land, 0, x, z + 8), at(again, 0, x, z + 8), "it is still there after a restart");
        land.forget();
        assertEquals(0, at(land, 0, x, z + 8));
        assertEquals(0, at(land, 4, x, z + 8));
    }

    @Test
    void theOrderInWhichChunksLoadDoesNotChangeTheShading() throws IOException {
        Painted down = new Painted(folder.resolve("down"), palette()), up = new Painted(folder.resolve("up"), palette());
        for (int i = 0; i < 3; i++) {
            fill(down, -50, -100 + i, GRASS, 64 + i, 0);
            fill(up, -50, -98 - i, GRASS, 66 - i, 0);
        }
        ByteBuffer a = ByteBuffer.allocateDirect(Source.BYTES), b = ByteBuffer.allocateDirect(Source.BYTES);
        for (int level = 0; level < 5; level++) {
            int px = -50 * 16 - Painted.GRID.left() >> level + 8, pz = -99 * 16 - Painted.GRID.top() >> level + 8;
            down.read(level, px, pz, a);
            up.read(level, px, pz, b);
            assertEquals(-1, a.clear().mismatch(b.clear()), "level " + level);
        }
    }

    @Test
    void deepWaterIsDarkerAndNothingOutsideTheMainAreaIsPainted() throws IOException {
        Painted land = new Painted(folder.resolve("painted.bin"), palette());
        fill(land, 0, -10, WATER, 60, 1);
        fill(land, 1, -10, WATER, 60, 14);
        assertTrue(shade(at(land, 0, 8, -152)) > shade(at(land, 0, 24, -152)));
        assertFalse(Painted.inside(0, 0));
        assertFalse(Painted.inside(-161, -10));
        assertTrue(Painted.inside(-160, -384));
        fill(land, 0, 5, GRASS, 64, 0);
        fill(land, 900, -300, GRASS, 64, 0);
    }

    @Test
    void aBrokenOrHalfForgottenFileStartsOver() throws IOException {
        Path file = folder.resolve("painted.bin");
        Files.writeString(file, "not a map");
        Painted land = new Painted(file, palette());
        fill(land, 0, -10, GRASS, 64, 0);
        assertEquals(GRASS * 4, at(land, 0, 8, -152) >> 8 & 255);
        assertEquals("not a map", Files.readString(folder.resolve("painted.unknown")), "what we can't read is kept aside");
    }

    @Test
    void pinsAreSavedAndEveryoneHears() {
        AtomicInteger heard = new AtomicInteger();
        Path file = folder.resolve("pins.json");
        Pins.start(file, problem -> { throw new AssertionError(problem); });
        Worker.finish();
        Pins.listen(heard::incrementAndGet);
        Pins.Pin pin = new Pins.Pin("Old Mill", 1, 2, 3, -1);
        Pins.add(pin);
        Pins.add(pin);
        assertEquals(1, heard.get());
        Worker.finish();
        assertTrue(Files.exists(file));
        Pins.remove(pin);
        assertEquals(List.of(), Pins.all());
        assertEquals(2, heard.get());
        Worker.finish();
    }
}
