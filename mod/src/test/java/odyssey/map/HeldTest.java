package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import odyssey.preview.Invented;
import odyssey.preview.Scratch;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class HeldTest {
    private final Held held = new Held();
    private final List<String> problems = new ArrayList<>();
    private final Path folder;
    private Painted land;

    @BeforeEach
    void open() throws IOException {
        int[] palette = new int[256];
        Arrays.fill(palette, 4, 256, -1);
        land = new Painted(folder.resolve("painted.bin"), palette);
    }

    private static Held.Seen hills(int x, int z, int lift) {
        byte[] colors = new byte[256];
        short[] tops = new short[256];
        for (int i = 0; i < 256; i++) {
            colors[i] = (byte) (1 + (i >> 5) % 3);
            tops[i] = (short) (60 + (i & 15) + (i >> 4) + lift);
        }
        return new Held.Seen(x, z, colors, tops, new byte[256]);
    }

    private boolean painted(int x, int z) {
        ByteBuffer out = ByteBuffer.allocateDirect(Source.BYTES);
        int px = x * 16 - Painted.GRID.left(), pz = z * 16 - Painted.GRID.top();
        land.read(4, px >> 12, pz >> 12, out);
        return out.getInt(((pz >> 4 & 255) << 8 | px >> 4 & 255) * 4) != 0;
    }

    HeldTest() throws IOException { folder = Scratch.folder(); }

    @Test
    void landIsHeldUntilTheWalkIsTrusted() {
        for (int x = 0; x < 5; x++) held.see(hills(x, -50, 0), 1, false, land);
        assertFalse(painted(0, -50));
        assertEquals(5, held.waiting());
        held.trust(1, land);
        for (int x = 0; x < 5; x++) assertTrue(painted(x, -50));
        assertEquals(0, held.waiting());
        held.see(hills(9, -50, 0), 1, false, land);
        assertTrue(painted(9, -50));
    }

    @Test
    void anotherJumpThrowsHeldLandAway() {
        for (int x = 0; x < 5; x++) held.see(hills(x, -50, 0), 1, false, land);
        held.turn(2);
        assertEquals(0, held.waiting());
        held.see(hills(20, -50, 0), 2, true, land);
        assertTrue(painted(20, -50));
        for (int x = 0; x < 5; x++) assertFalse(painted(x, -50));
        held.see(hills(30, -50, 0), 3, false, land);
        assertFalse(painted(30, -50), "trust ends with the walk");
    }

    @Test
    void onlySoMuchIsHeld() {
        for (int i = 0; i < Held.MOST + 100; i++) held.see(hills(i % 100, -50 - i / 100, 0), 1, false, land);
        assertEquals(Held.MOST, held.waiting());
    }

    @Test
    void landThatWasPaintedBeforeIsRecognised() {
        for (int x = 0; x < 4; x++) held.see(hills(x, -50, 0), 1, true, land);
        held.see(hills(40, -50, 0), 2, false, land);
        for (int x = 0; x < 2; x++) assertFalse(held.see(hills(x, -50, 0), 2, false, land));
        assertFalse(painted(40, -50));
        assertTrue(held.see(hills(2, -50, 0), 2, false, land));
        assertTrue(painted(40, -50));
    }

    @Test
    void oneChunkThatComesBackThreeTimesProvesNothing() {
        for (int x = 0; x < 3; x++) held.see(hills(x, -50, 0), 1, true, land);
        for (int i = 0; i < 9; i++) assertFalse(held.see(hills(i % 2, -50, 0), 2, false, land));
        assertTrue(held.see(hills(2, -50, 0), 2, false, land));
    }

    @Test
    void theSameShapeAtAnotherHeightIsNotTheSameLand() {
        for (int lift : new int[] {-512, -256, 256, 512}) {
            for (int x = 0; x < 5; x++) held.see(hills(x, -50, 0), 1, true, land);
            for (int x = 0; x < 5; x++) assertFalse(held.see(hills(x, -50, lift), 2, false, land), "lifted by " + lift);
            held.turn(1);
        }
    }

    @Test
    void aMapFromBeforeTheHeightsWereKeptStaysAndIsSimplyNotRecognised() throws IOException {
        for (int x = 0; x < 5; x++) held.see(hills(x, -50, 0), 1, true, land);
        Path old = folder.resolve("old.bin");
        try (var from = java.nio.channels.FileChannel.open(folder.resolve("painted.bin")); var to = java.nio.channels.FileChannel.open(old, java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE)) {
            from.transferTo(0, from.size() - 18 * 16 * 24 * 16 * 2, to);
        }
        int[] palette = new int[256];
        Arrays.fill(palette, 4, 256, -1);
        land = new Painted(old, palette);
        assertTrue(painted(2, -50));
        assertFalse(land.matches(hills(2, -50, 0)));
        held.see(hills(2, -50, 0), 7, true, land);
        assertTrue(land.matches(hills(2, -50, 0)));
    }

    @Test
    void aRoomAtTheSameCoordinatesChangesNothing() {
        for (int x = 0; x < 9; x++) held.see(hills(x, -50, 0), 1, true, land);
        for (int x = 0; x < 9; x++) assertFalse(held.see(hills(x, -50, 25), 2, false, land));
        for (int x = 0; x < 9; x++) assertTrue(land.matches(hills(x, -50, 0)), "the land is as it was");
        held.turn(3);
        assertEquals(0, held.waiting());
    }

    @Test
    void flatGroundLooksLikeAnyFloorSoItProvesNothing() {
        for (int x = 0; x < 9; x++) {
            Held.Seen floor = new Held.Seen(x, -50, new byte[256], new short[256], new byte[256]);
            Arrays.fill(floor.colors(), (byte) 11);
            held.see(floor, 1, true, land);
            assertFalse(land.matches(floor));
        }
    }

    @Test
    void theKnownRoomIsNeverPainted() {
        assertFalse(Painted.inside(1536 >> 4, -2048 >> 4));
        assertFalse(Painted.inside(2047 >> 4, -1537 >> 4));
        assertTrue(Painted.inside((1536 >> 4) - 1, -2048 >> 4));
        assertTrue(Painted.inside(1536 >> 4, (-2048 >> 4) - 1));
        assertTrue(Painted.inside(1536 >> 4, -1536 >> 4));
        held.see(hills(100, -100, 0), 1, true, land);
        assertFalse(painted(100, -100));
    }

    @Test
    void placesAreFoundInEveryDirectionAndKeptSmall() {
        Places places = new Places(100, 64, -200, -31, -20, 33, 100, 64, -200);
        assertEquals(2, places.size());
        for (int dx : new int[] {-16, 0, 16}) for (int dz : new int[] {-16, 0, 16}) {
            assertEquals(100L << 32 | -200 & 0xFFFFFFFFL, places.near(100 + dx, 60, -200 + dz, 16, 8));
            assertEquals(-31L << 32 | 33, places.near(-31 + dx, -20, 33 + dz, 16, 8));
        }
        for (int x = -40; x < 40; x++) assertEquals((long) x << 32 | -700 & 0xFFFFFFFFL, new Places(x, 200, -700).near(x, 200, -700, 0, 0));
        assertEquals(Long.MIN_VALUE, places.near(117, 64, -200, 16, 8));
        assertEquals(Long.MIN_VALUE, places.near(100, 73, -200, 16, 8));
    }

    @Test
    void placesComeFromTheLookupOnceAndThenFromTheirOwnSmallFile() throws IOException {
        Path lookup = folder.resolve("lookup.bin"), file = folder.resolve("cache").resolve("places.bin");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Invented.everywhere().write(bytes);
        Files.write(lookup, bytes.toByteArray());
        int size = Places.load(file, lookup, "test", problems::add).size();
        assertTrue(size > 100, size + " places");
        byte[] kept = Files.readAllBytes(file);
        Files.writeString(lookup, "broken");
        assertEquals(size, Places.load(file, lookup, "test", problems::add).size());
        assertArrayEquals(kept, Files.readAllBytes(file));
        assertEquals(List.of(), problems);
        Files.setLastModifiedTime(file, FileTime.fromMillis(0));
        Files.write(lookup, bytes.toByteArray());
        Places.load(file, lookup, "test", problems::add);
        assertTrue(Files.getLastModifiedTime(file).toMillis() > 0, "an old file is read again");
    }
}
