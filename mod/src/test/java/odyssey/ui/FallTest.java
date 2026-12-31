package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import odyssey.Screen;
import odyssey.hud.Spot;
import odyssey.level.Corner;
import odyssey.level.Dots;
import odyssey.level.Sign;
import odyssey.preview.Gl;
import odyssey.preview.Letters;
import odyssey.preview.SkyGl;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class FallTest {
    private static final int MAIN = 0xFF4F7DF3, ACCENT = 0xFFC4D7FF;

    private record Word(String text, int x, int y, int wide, int scale, int color) {}

    private static double light(double r, double g, double b) {
        double out = 0;
        double[] parts = {r, g, b}, much = {.2126, .7152, .0722};
        for (int i = 0; i < 3; i++) out += much[i] * (parts[i] / 255 <= .04045 ? parts[i] / 255 / 12.92 : Math.pow((parts[i] / 255 + .055) / 1.055, 2.4));
        return out;
    }

    @ParameterizedTest
    @CsvSource({"1920,1080,4,2,false,false", "1920,1080,3,0,false,false", "1920,1080,4,1,false,false", "1280,720,2,2,true,false", "854,480,2,2,false,false", "2560,1440,4,2,false,false", "1920,1080,4,2,false,true"})
    void everyWordLiesInTheDensePartOfASmallNight(int width, int height, int dot, int side, boolean up, boolean contrast) throws Exception {
        Screen.gl();
        SkyGl sky = new SkyGl();
        Letters own = Screen.letters();
        for (int gains = 1; gains <= 3; gains++) {
            Corner corner = new Corner(MAIN, ACCENT, (sound, share) -> {});
            corner.ways(false, false, contrast, 5);
            corner.progress("a", "raid", "Complete 2 guild raids", 1, 1, 2);
            if (gains > 1) corner.progress("b", "guild", "Earn 950M guild XP together on a very long evening", 61_000_000, 310_000_000L, 950_000_000L);
            if (gains > 2) corner.pop(null, Sign.SHARD, "Boat race", "", 40);
            List<Word> words = new ArrayList<>();
            Corner.Letters letters = new Corner.Letters() {
                @Override
                public int width(String text) { return own.width(text, false); }
                @Override
                public void text(String text, int x, int y, int color, float seen) { if (seen > .5f) words.add(new Word(text, x, y, width(text), 1, color)); }
                @Override
                public void large(String text, int x, int y, int color, float seen) { if (seen > .5f) words.add(new Word(text, x, y, width(text), 2, color)); }
            };
            Spot spot = new Spot(side, up, side == 0 ? 3 : side == 1 ? width / dot / 2 : width / dot - 3, up ? height / dot - 3 : 3, 1, true);
            float now = 0;
            for (; now < 2.5f; now += 1 / 60f) {
                words.clear();
                corner.tick(now, true, true);
                corner.paint(new Dots(), letters, now, width / dot, height / dot, spot, true);
            }
            ByteBuffer white = ByteBuffer.allocateDirect(width * height * 4);
            while (white.hasRemaining()) white.put((byte) -1);
            ByteBuffer pixels = sky.fall(corner.fall(), now, MAIN, ACCENT, Gl.texture(width, height, white.flip(), 0x1908), width, height, dot);
            for (Word word : words) for (int x = 0; x < word.wide * word.scale; x += 8) {
                double r = 0, g = 0, b = 0;
                int many = 0;
                for (int j = 0; j < 8 * word.scale * dot; j += 2) for (int i = 0; i < 8 * dot; i += 2) {
                    int px = (word.x + x) * dot + i, py = word.y * dot + j;
                    if (px < 0 || px >= width || py < 0 || py >= height) continue;
                    int at = ((height - 1 - py) * width + px) * 4;
                    r += pixels.get(at) & 255;
                    g += pixels.get(at + 1) & 255;
                    b += pixels.get(at + 2) & 255;
                    many++;
                }
                double ratio = (light(word.color >> 16 & 255, word.color >> 8 & 255, word.color & 255) + .05) / (light(r / many, g / many, b / many) + .05);
                assertTrue(ratio >= (contrast ? 7 : 4.5), "%s, column %d of %s, %d gains: %.2f".formatted(word.text, x, spot, gains, ratio));
            }
            if (gains > 1) continue;
            int left = width, right = 0, top = height, bottom = 0;
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) if ((pixels.get(((height - 1 - y) * width + x) * 4) & 255) < 225) {
                left = Math.min(left, x);
                right = Math.max(right, x + 1);
                top = Math.min(top, y);
                bottom = Math.max(bottom, y + 1);
            }
            assertTrue(right - left <= width * (width / dot < 480 || side == 1 ? .55f : .5f) && bottom - top <= height * .32f, "One gain takes %.0f%% x %.0f%%".formatted(100f * (right - left) / width, 100f * (bottom - top) / height));
            System.out.printf("%s %dx%d at %d: %.0f%% x %.0f%%%n", spot, width, height, dot, 100f * (right - left) / width, 100f * (bottom - top) / height);
        }
    }
}
