package odyssey.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.junit.jupiter.api.Test;

class FilmTest {
    @Test void averagesTheEntireFootprintAndWeightsTranslucentPixelsByCoverage() {
        var image = new BufferedImage(3, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0xffff0000);
        image.setRGB(1, 0, 0xff0000ff);
        image.setRGB(2, 0, 0x0000ff00);
        assertEquals(0xaa800080, Film.shrink(image, 1, 1).getRGB(0, 0));
        assertEquals(0xffaa0055, Film.shrink(image, 2, 1).getRGB(0, 0));
    }

    private static byte[] twoColors(int count) throws IOException { return sequence(count, 0); }

    private static byte[] sequence(int count, int delay) throws IOException {
        var writer = ImageIO.getImageWritersByFormatName("gif").next();
        var out = new ByteArrayOutputStream();
        try (var stream = new MemoryCacheImageOutputStream(out)) {
            writer.setOutput(stream);
            writer.prepareWriteSequence(null);
            var pixel = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
            for (int i = 0; i < count; i++) {
                pixel.setRGB(0, 0, i % 2 == 0 ? 0xffff0000 : 0xff0000ff);
                if (i == 99) pixel.setRGB(0, 0, 0xff00ff00);
                var params = writer.getDefaultWriteParam();
                var meta = writer.getDefaultImageMetadata(javax.imageio.ImageTypeSpecifier.createFromRenderedImage(pixel), params);
                String format = meta.getNativeMetadataFormatName();
                var root = (javax.imageio.metadata.IIOMetadataNode) meta.getAsTree(format);
                var control = (javax.imageio.metadata.IIOMetadataNode) root.getElementsByTagName("GraphicControlExtension").item(0);
                control.setAttribute("delayTime", String.valueOf(delay));
                meta.setFromTree(format, root);
                writer.writeToSequence(new IIOImage(pixel, null, meta), params);
            }
            writer.endWriteSequence();
        } finally { writer.dispose(); }
        return out.toByteArray();
    }

    private static byte[] claiming(byte[] gif, int width, int height) {
        gif[6] = (byte) width;
        gif[7] = (byte) (width >> 8);
        gif[8] = (byte) height;
        gif[9] = (byte) (height >> 8);
        return gif;
    }

    @Test void aTinyGifThatClaimsAHugeCanvasCostsNothing() throws Exception {
        byte[] raw = claiming(twoColors(48), 4096, 4096);
        assertTrue(raw.length < 4096);
        for (int size : new int[] {64, 768}) {
            var film = assertTimeout(java.time.Duration.ofSeconds(2), () -> Film.decode(raw, size));
            assertEquals(1, film.timing().ends().length);
            assertEquals(size, film.timing().width());
            assertEquals(0xffff0000, film.sheet().getRGB(0, 0));
            assertEquals(0, film.sheet().getRGB(size - 1, size - 1));
        }
        assertEquals(48, Film.decode(claiming(twoColors(48), 1580, 1580), 64).timing().ends().length);
        assertEquals(1, Film.decode(twoColors(5000), 64).timing().ends().length);
    }

    @Test void theOnlyFrameOfALargeGifKeepsItsPlace() throws Exception {
        var out = new ByteArrayOutputStream();
        var red = new BufferedImage(1024, 1024, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 1024; y++) for (int x = 0; x < 1024; x++) red.setRGB(x, y, 0xff0000);
        ImageIO.write(red, "gif", out);
        byte[] raw = claiming(out.toByteArray(), 4096, 4096);
        int at = 0;
        while (raw[at] != 0x2c || raw[at + 1] != 0 || raw[at + 2] != 0 || raw[at + 5] != 0 || raw[at + 6] != 4 || raw[at + 7] != 0 || raw[at + 8] != 4) at++;
        raw[at + 2] = 8;
        raw[at + 4] = 4;
        var sheet = Film.decode(raw, 64).sheet();
        for (int[] spot : new int[][] {{32, 16, 1}, {47, 31, 1}, {31, 16, 0}, {48, 16, 0}, {32, 15, 0}, {32, 32, 0}})
            assertEquals(spot[2] == 1 ? 0xffff0000 : 0, sheet.getRGB(spot[0], spot[1]), spot[0] + ", " + spot[1]);
    }

    @Test void aLargePhotoIsThinnedOutBeforeItIsAveraged() throws Exception {
        var photo = new BufferedImage(4096, 4096, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 4096; y++) for (int x = 0; x < 4096; x++) photo.setRGB(x, y, x < 2048 ? 0xff0000 : 0x0000ff);
        var out = new ByteArrayOutputStream();
        ImageIO.write(photo, "png", out);
        for (int size : new int[] {64, 768}) {
            var film = Film.decode(out.toByteArray(), size);
            assertEquals(size, film.timing().width());
            assertEquals(0xffff0000, film.sheet().getRGB(0, size - 1));
            assertEquals(0xffff0000, film.sheet().getRGB(size / 2 - 2, 0));
            assertEquals(0xff0000ff, film.sheet().getRGB(size / 2 + 1, 0));
            assertEquals(0xff0000ff, film.sheet().getRGB(size - 1, size - 1));
        }
    }

    @Test void aGifWithFarTooMuchToDrawIsAStillPicture() throws Exception {
        var writer = ImageIO.getImageWritersByFormatName("gif").next();
        var out = new ByteArrayOutputStream();
        try (var stream = new MemoryCacheImageOutputStream(out)) {
            writer.setOutput(stream);
            writer.prepareWriteSequence(null);
            var large = new IIOImage(new BufferedImage(4096, 4096, BufferedImage.TYPE_BYTE_BINARY), null, null);
            for (int i = 0; i < 17; i++) writer.writeToSequence(large, writer.getDefaultWriteParam());
            writer.endWriteSequence();
        } finally { writer.dispose(); }
        var film = Film.decode(out.toByteArray(), 32);
        assertEquals(1, film.timing().ends().length);
        assertEquals(32, film.timing().width());
    }

    @Test void frameSelectionLoopsAndReducedMotionKeepsTheFirstFrame() throws Exception {
        var movie = Film.decode(twoColors(2), 32);
        var timing = movie.timing();
        assertEquals(2, timing.ends().length);
        assertEquals(0xffff0000, movie.sheet().getRGB(0, 0));
        assertEquals(0xff0000ff, movie.sheet().getRGB(1, 0));
        assertEquals(0, timing.frame(0, true));
        assertEquals(1, timing.frame(timing.ends()[0], true));
        assertEquals(0, timing.frame(timing.ends()[0], false));
        assertEquals(0, timing.frame(timing.ends()[1], true));
    }

    @Test void longAnimationsKeepTheirEndAndFullDuration() throws Exception {
        var film = Film.decode(sequence(100, 2), 32);
        var timing = film.timing();
        int last = timing.ends().length - 1;
        assertEquals(47, last);
        assertEquals(2000, timing.ends()[last]);
        assertEquals(0xff00ff00, film.sheet().getRGB(last % timing.columns(), last / timing.columns()));
        assertEquals(last, timing.frame(1999, true));
        assertEquals(0, timing.frame(2000, true));
        for (int delay : new int[]{0, 1, 2, 8})
            assertEquals(delay <= 1 ? 100 : delay * 10, Film.decode(sequence(2, delay), 32).timing().ends()[0]);
    }

    @Test void incompleteTailKeepsTheCompleteFrames() throws Exception {
        byte[] raw = sequence(7, 4);
        var film = Film.decode(java.util.Arrays.copyOf(raw, raw.length - 13), 32);
        assertTrue(film.timing().ends().length >= 5);
        assertEquals(0xffff0000, film.sheet().getRGB(0, 0));
    }

    @Test void capsFrameCountAndRejectsOversizedLogicalScreensBeforeCompositing() throws Exception {
        byte[] raw = twoColors(55);
        assertEquals(48, Film.decode(raw, 32).timing().ends().length);
        raw[7] = 100;
        assertThrows(IOException.class, () -> Film.decode(raw, 32));
    }
}
