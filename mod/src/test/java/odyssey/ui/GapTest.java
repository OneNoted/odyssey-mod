package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import odyssey.Screen;
import odyssey.level.Peaks;
import odyssey.level.Show;
import odyssey.preview.Gl;
import odyssey.preview.SkyGl;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class GapTest {
    private static final int DOT = 2, MAIN = 0xFF4F7DF3, ACCENT = 0xFFC4D7FF;

    private static float[] density(SkyGl sky, Show show, float t, int width, int height) throws Exception {
        ByteBuffer[] over = new ByteBuffer[2];
        for (int i = 0; i < 2; i++) {
            ByteBuffer world = ByteBuffer.allocateDirect(width * height * 4);
            while (world.hasRemaining()) world.put((byte) -i);
            over[i] = sky.draw(show, t, MAIN, ACCENT, Gl.brief(Gl.texture(width, height, world.flip(), 0x1908)), width, height, false);
        }
        float[] out = new float[width * height];
        for (int i = 0; i < out.length; i++) out[(height - 1 - i / width) * width + i % width] = 1 - ((over[1].get(i * 4) & 255) - (over[0].get(i * 4) & 255)) / 255f;
        return out;
    }

    private static float most(float[] density, int width, int left, int top, int right, int bottom) {
        float most = 0;
        for (int y = top; y < bottom; y++) for (int x = left; x < right; x++) most = Math.max(most, density[y * width + x]);
        return most;
    }

    private static SkyGl sky;

    private static SkyGl sky() throws IOException { return sky == null ? sky = new SkyGl() : sky; }

    @ParameterizedTest
    @CsvSource({"40,1920,1080", "10,1280,720"})
    void theNightIsASoftDomeThatHoldsTheWords(int level, int width, int height) throws Exception {
        Screen.gl();
        SkyGl sky = sky();
        Show show = Show.level(level, false);
        float[] hold = density(sky, show, 4.5f, width, height);
        assertTrue(most(hold, width, 0, 0, 1, height) <= .12f && most(hold, width, width - 1, 0, width, height) <= .12f, "The night runs out towards the sides");
        assertTrue(most(hold, width, 0, Math.round(height * .78f), width, height) < .012f, "Nothing changes in the lower part");
        int dot = show.dot(), middle = Math.round(show.x()), top = Math.round(show.y()) + Show.WORDS * dot;
        for (int y = top; y < top + 18 * dot; y++) for (int x = middle - 45 * dot; x < middle + 45 * dot; x++) assertTrue(hold[y * width + x] >= .70f, "The words need a dark ground at " + x + ", " + y);
        for (float t : new float[] {.004f, show.length() - .004f}) assertTrue(most(density(sky, show, t, width, height), width, 0, 0, width, height) < .04f, "It comes from the top and goes back there, at " + t);
    }

    private static ByteBuffer held(SkyGl sky, Show show, int width, int height) {
        return sky.draw(show, 3.2f, MAIN, ACCENT, Gl.brief(Gl.texture(width, height, ByteBuffer.allocateDirect(width * height * 4), 0x1908)), width, height, false);
    }

    private static int shifted(ByteBuffer pixels, ByteBuffer sheet, int tier, Show show, int width, int height) {
        int dot = show.dot(), best = 99;
        double most = 0;
        for (int shift = -6; shift <= 6; shift++) {
            double fits = 0;
            for (int y = 0; y < 96; y++) for (int x = 0; x < 144; x++) {
                int at = ((tier / 3 * 96 + y) * Peaks.WIDE + tier % 3 * 144 + x) * 4;
                if ((sheet.get(at + 1) & 255) < 250) continue;
                int across = width / 2 + (x - 72 + shift) * dot + dot / 2, down = Math.round(show.y()) + (y - 48) * dot + dot / 2;
                fits += ((sheet.get(at) & 255) - 110) * (pixels.get(((height - 1 - down) * width + across) * 4) & 255);
            }
            if (fits <= most) continue;
            most = fits;
            best = shift;
        }
        return best;
    }

    @ParameterizedTest
    @CsvSource({"1920,1080", "1280,720", "2560,1440", "1366,768"})
    void everyBodyAndItsWordsShareTheMiddleOfTheScreen(int width, int height) throws Exception {
        Screen.gl();
        SkyGl sky = sky();
        ByteBuffer sheet;
        try (var in = GapTest.class.getResourceAsStream("/assets/brand/peaks.png")) { sheet = Peaks.read(in); }
        for (int tier = 0; tier < 6; tier++) {
            Show show = Show.level(Math.max(1, tier * 10), false);
            assertEquals(0, shifted(held(sky, show, width, height), sheet, tier, show, width, height), "mountain " + tier + " stands where its picture says");
        }
    }
}
