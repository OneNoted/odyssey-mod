package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import odyssey.Screen;
import odyssey.chat.Channel;
import odyssey.chat.ChannelView;
import odyssey.chat.Pings;
import odyssey.preview.Preview.Stage;
import org.junit.jupiter.api.Test;

final class KitTest {
    @Test
    void theQuietestTextStaysReadableOverSnowAndClouds() {
        Theme t = new Theme(0xFF4F7DF3, 0xFFC4D7FF, false);
        int snow = Kit.bright(t);
        for (int bare : new int[] {t.bare, t.soft, t.b, Theme.TEXT}) assertTrue(Color.contrast(bare, snow) >= 4.5, Integer.toHexString(bare) + " on the brightest cloud: " + Color.contrast(bare, snow));
        for (int ground : new int[] {t.picked, t.touched, t.panelled}) for (int text : new int[] {t.quiet, t.soft, t.b}) assertTrue(Color.contrast(text, ground) >= 4.5, Integer.toHexString(text) + " on a solid part: " + Color.contrast(text, ground));
        for (int role : new int[] {0xFF1F2A8C, 0xFFE56CA8, 0xFF4FB44E, 0xFF5A1010}) assertTrue(Color.contrast(Theme.readable(role, t.picked), t.picked) >= 4.5, "a role in " + Integer.toHexString(role));
    }

    @Test
    void theChosenRowsTextLiesAboveItsGround() throws IOException {
        Stage stage = Screen.stage(2, true);
        ChannelView view = new ChannelView();
        stage.ui.calm();
        stage.ui.open(view, 0);
        view.show(true, Channel.Status.MEMBER, List.of(new Pings.Match("@def", "Defense"), new Pings.Match("@dock", "Dock")), 0, 480, 270, 2, 478, 256, 4, 470);
        stage.frame(1);
        Quads q = stage.ui.quads;
        int ground = -1, letters = -1;
        for (int i = 0; i < q.count(); i++) {
            if (q.color(i, 1) == stage.ui.theme().picked && q.height(i) == 32) ground = i;
            if (letters < 0 && ground >= 0 && (q.flags(i) & 7) == Quads.GLYPH && q.top(i) >= q.top(ground) && q.top(i) < q.top(ground) + 32) letters = i;
        }
        assertTrue(ground >= 0 && letters > ground, "ground " + ground + ", letters " + letters);
    }
}
