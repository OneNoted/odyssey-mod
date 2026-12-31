package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import odyssey.Screen;
import odyssey.level.Show;
import odyssey.preview.Gl;
import odyssey.preview.SkyGl;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class GapTest {
    private static final int DOT = 2, MAIN = 0xFF4F7DF3, ACCENT = 0xFFC4D7FF;

    private static int[] box(ByteBuffer pixels, int width, int height, int left, int top, int right, int bottom, int near, int... colors) {
        int[] box = {right, bottom, -1, -1};
        for (int y = top; y < bottom; y++) for (int x = left; x < right; x++) for (int color : colors) {
            int at = ((height - 1 - y) * width + x) * 4, far = 0;
            for (int c = 0; c < 3; c++) far = Math.max(far, Math.abs((color >> 16 - c * 8 & 255) - (pixels.get(at + c) & 255)));
            if (far <= near) box = new int[] {Math.min(box[0], x), Math.min(box[1], y), Math.max(box[2], x + 1), Math.max(box[3], y + 1)};
        }
        assertTrue(box[2] > 0, "Nothing found");
        return box;
    }

    private static SkyGl sky;

    private static SkyGl sky() throws IOException { return sky == null ? sky = new SkyGl() : sky; }

    @ParameterizedTest
    @CsvSource({"1,1920,1080", "20,1920,1080", "1250,1920,1080", "1000000,1920,1080", "20,1280,720", "1250,2560,1440"})
    void theShardAndItsNumberShareTheMiddleOfTheScreen(int amount, int width, int height) throws Exception {
        Screen.gl();
        int world = Gl.texture(width, height, ByteBuffer.allocateDirect(width * height * 4), 0x1908);
        int letters = Screen.letters().width(Show.text(amount), false);
        Show show = Show.shards(amount, false).measure(letters);
        ByteBuffer pixels = sky().draw(show, 2.6f, MAIN, ACCENT, world, world, width, height, false);
        int dot = show.dot(), middle = Math.round(show.x(0, 1)), tall = 80 * dot;
        assertEquals(width / 2, middle);
        int[] shard = box(pixels, width, height, middle - 90 * dot, 0, middle + 30 * dot, tall, 3, 0xFFA585FF, 0xFF7350EE);
        int left = shard[0] - dot, right = Math.round(middle + show.words() * dot) + (letters - 1) * 2 * dot + dot;
        assertEquals(left, width - right, 1, "left and right of the group");
        assertEquals(19 * dot, shard[2] - shard[0]);
        int[] whole = box(pixels, width, height, shard[0] - 3 * dot, 0, shard[2] + 3 * dot, tall, 3, 0xFF070B1F, 0xFF7350EE);
        float number = Math.round(show.y(0, 1) + Show.NUMBER_TOP * dot) + 7 * dot, top = Math.max(0, show.y(0, 1) - 21.5f * dot);
        assertEquals(whole[3], show.y(0, 1) + 21.5f * dot, dot, "the outline ends where it should");
        assertEquals((top + whole[3]) / 2, number, dot / 2f + .5f, "the number is level with the shard");
    }
}
