package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import odyssey.Screen;
import odyssey.preview.Letters;
import odyssey.preview.Preview;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

final class CentreTest {
    private static final int DOT = 2;
    private int checked;

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4})
    void channelFollowsBothEdgesAndTextOfTheInput(int scale) throws IOException {
        var stage = new Preview.Stage(Letters.own(), scale, 0xff4f7df3, 0xffc4d7ff, true);
        var bar = new odyssey.chat.ChannelView();
        bar.show(true, odyssey.chat.Channel.Status.MEMBER, java.util.List.of(), 0, 480, 270, 2, 478, 256, 4, 0);
        stage.ui.calm();
        stage.ui.open(bar, 0);
        stage.ui.frame(0, 480 * scale, 270 * scale, scale, true, true);
        var data = stage.ui.quads.data();
        assertEquals(4 * scale, stage.ui.labels().getFirst().x());
        assertEquals(3, stage.ui.quads.count());
        for (int i = 0; i < 3; i++) {
            int left = data.getInt(i * Quads.BYTES + Quads.AT) & 65535;
            int width = data.getInt(i * Quads.BYTES + Quads.SIZE) & 65535;
            assertEquals(2 * scale, left);
            assertEquals(478 * scale, left + width);
        }
    }

    @Test
    void everyIconHasAMiddleDot() {
        for (Icon icon : Icon.values()) assertTrue(icon.wide % 2 == 1 && icon.tall % 2 == 1, icon + " is " + icon.wide + " by " + icon.tall + ", so it can't sit in the middle");
    }

    @ParameterizedTest
    @ValueSource(strings = {"parts", "parts-press", "lookup", "picture"})
    void whatIsOnAButtonSitsExactlyInItsMiddle(String scene) throws IOException {
        Letters letters = Screen.letters();
        Preview.Shot shot = Preview.shot(scene, letters, DOT, 0xFF4F7DF3, 0xFFC4D7FF);
        ByteBuffer pixels = Screen.gl().draw(shot.ui(), shot.width(), shot.height(), false);
        walk(shot.ui(), shot.ui().window(), pixels, shot.width(), shot.height());
        assertTrue(checked > 0, "No buttons on " + scene);
    }

    private void walk(Ui ui, Node node, ByteBuffer pixels, int width, int height) {
        for (Node kid : node.kids) walk(ui, kid, pixels, width, height);
        if (!node.role.equals("Button") || node.lock != null) return;
        int x0 = node.at[0] + 1, y0 = node.at[1] + 1 + (ui.pressed(node) ? 2 : node.bare ? 1 : 0), x1 = node.at[0] + node.size[0] - 1, y1 = y0 + 15;
        for (Paint.Item item : ui.items()) {
            int x = item.x() / DOT, y = item.y() / DOT;
            if (x < x0 || x >= x1 || y < y0 - 2 || y >= y1) continue;
            assertEquals(x - x0, x1 - x - item.w(), node.label + ": left and right of its picture");
            assertEquals(y - y0, y1 - y - item.h(), node.label + ": above and below its picture");
            checked++;
            return;
        }
        int left = 999, right = -1, top = 999, bottom = -1;
        for (int y = y0; y < y1; y++) for (int x = x0 + 3; x < x1 - 3; x++) {
            int at = ((height - 1 - y * DOT - 1) * width + x * DOT + 1) * 4;
            if (Color.lch((pixels.get(at) & 255) << 16 | (pixels.get(at + 1) & 255) << 8 | pixels.get(at + 2) & 255)[0] < .5) continue;
            left = Math.min(left, x);
            right = Math.max(right, x);
            top = Math.min(top, y);
            bottom = Math.max(bottom, y);
        }
        assertTrue(right >= 0, node.label + " is empty");
        assertEquals(left - x0, x1 - right - 1, node.label + ": left and right");
        if (!node.label.matches(".*[gjpqy].*")) assertEquals(top - y0, y1 - bottom - 1, node.label + ": above and below");
        checked++;
    }
}
