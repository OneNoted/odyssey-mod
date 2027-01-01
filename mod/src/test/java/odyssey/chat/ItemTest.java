package odyssey.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;
import javax.imageio.ImageIO;
import odyssey.net.Wire;
import org.junit.jupiter.api.Test;

class ItemTest {
    private static List<InputStream> files(String space, String path) throws IOException {
        var out = new ByteArrayOutputStream();
        if (path.endsWith(".png")) {
            var sheet = new BufferedImage(16, 8, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 8; y++) for (int x = 8; x < 13; x++) sheet.setRGB(x, y, -1);
            ImageIO.write(sheet, "png", out);
        } else if (path.equals("font/default.json")) out.writeBytes("""
            {"providers":[{"type":"reference","id":"test:more"},{"type":"space","advances":{" ":4,"<":-3}}]}""".getBytes());
        else if (space.equals("test")) out.writeBytes("""
            {"providers":[{"type":"bitmap","file":"test:sheet.png","ascent":7,"chars":["AB"]}]}""".getBytes());
        else return List.of();
        return List.of(new ByteArrayInputStream(out.toByteArray()));
    }

    private static Glyphs.Run run(String text, int color) { return new Glyphs.Run(text, "minecraft:default", color, 0xFF111111, false); }

    @Test void aSharedItemIsDrawnWithTheFontsOfTheGame() throws IOException {
        var glyphs = new Glyphs(ItemTest::files);
        assertEquals(6 + 4 + 6 - 3, glyphs.width(List.of(run("B B<", 0), new Glyphs.Run("B", "gone:font", 0, 0, false))));
        var image = ImageIO.read(new ByteArrayInputStream(ItemCard.png(List.of(List.of(run(" B", 0xFF0000)), List.of(run("\uE000", 0))), glyphs)));
        assertEquals(44, image.getWidth());
        assertEquals(74, image.getHeight());
        assertEquals(0xFFFF0000, image.getRGB(20, 22));
        assertEquals(0xFF111111, image.getRGB(31, 38));
        assertEquals(0xFF0B1020, image.getRGB(20, 50));
    }

    @Test void labelsAndLongPicturesStayBounded() throws IOException {
        var item = new Wire.Item("wynntils", "encoded", "Blade", 123);
        var chat = new Wire.Chat(1, "id", "guild", null, null, "g", "Pip", "buy encoded", "now", null, null, List.of(item), null, null, null);
        assertEquals("buy [Blade]", ItemCard.labels(chat));
        var png = ItemCard.png(Collections.nCopies(300, List.of(run("B".repeat(200), 123))), new Glyphs(ItemTest::files));
        var image = ImageIO.read(new ByteArrayInputStream(png));
        assertTrue(png.length <= 65536 && image.getWidth() <= 1024 && image.getHeight() <= 2048);
        var chance = new java.util.Random(7);
        var noisy = java.util.stream.IntStream.range(0, 99).mapToObj(row -> java.util.stream.IntStream.range(0, 80).mapToObj(at -> run("B", chance.nextInt(0x1000000))).toList()).toList();
        int whole = (99 * 10 + 17) * 2, cut = ImageIO.read(new ByteArrayInputStream(ItemCard.png(noisy, new Glyphs(ItemTest::files)))).getHeight();
        assertTrue(ItemCard.png(noisy, new Glyphs(ItemTest::files)).length <= 65536);
        assertTrue(cut > 100 && cut <= whole);
    }
}
