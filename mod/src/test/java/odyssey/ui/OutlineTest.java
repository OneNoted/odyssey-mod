package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;
import odyssey.Screen;
import odyssey.preview.Letters;
import odyssey.preview.Preview;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

final class OutlineTest {
    private static final int WIDE = 480, TALL = 270, WHITE = 0xFFFFFFFF, PAPER = 0xFF3080C0;

    private static int[] draw(int dot, boolean outlined, boolean ink, boolean bold) throws IOException {
        Letters letters = Screen.letters();
        Preview.Stage stage = new Preview.Stage(letters, dot, 0xFF4F7DF3, 0xFFC4D7FF, true);
        stage.ui.open(new Ui.View() {
            @Override
            public String title() { return "Test"; }
            @Override
            public Node build(Ui ui) {
                return Node.stack().size(200, 60).paint(p -> {
                    p.box(0, 0, 200, 60).fill(PAPER);
                    Runnable draw = () -> {
                        p.text("Ragni, x -880", 20, 20, 160, WHITE);
                        p.icon(Icon.PIN, 20, 36, WHITE);
                        if (bold) p.bold("Bold Ragni", 40, 36, 140, WHITE);
                    };
                    if (ink && outlined) p.outlined(draw);
                    else if (ink) draw.run();
                });
            }
        }, 0);
        stage.frame(1);
        ByteBuffer pixels = Screen.gl().draw(stage.ui, WIDE * dot, TALL * dot, false);
        int[] out = new int[WIDE * TALL * dot * dot + 1];
        for (int i = 0; i < out.length - 1; i++) out[i] = (pixels.get(i * 4) & 255) << 16 | (pixels.get(i * 4 + 1) & 255) << 8 | pixels.get(i * 4 + 2) & 255;
        out[out.length - 1] = stage.ui.quads.count();
        return out;
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 5})
    void everyLetterAndIconHasExactlyOneBlackDotAround(int dot) throws IOException {
        int[] bare = draw(dot, false, false, false), inked = draw(dot, false, true, false), outlined = draw(dot, true, true, false);
        assertEquals(inked[inked.length - 1], outlined[outlined.length - 1], "it takes more shapes");
        compare(dot, bare, inked, outlined);
        compare(dot, bare, draw(dot, false, true, true), draw(dot, true, true, true));
    }

    private static Ui show(boolean plain, java.util.function.Consumer<Paint> paint) throws IOException {
        Ui ui = new Preview.Stage(Letters.own(), 3, 0xFF4F7DF3, 0xFFC4D7FF, true).ui;
        ui.open(new Ui.View() {
            @Override
            public String title() { return "Test"; }
            @Override
            public Node build(Ui ui) { return Node.stack().size(200, 60).paint(paint); }
        }, 0);
        ui.frame(1, WIDE * 3, TALL * 3, 3, true, plain);
        return ui;
    }

    @Test
    void anOutlineInsideAnotherDoesNotEndIt() throws IOException {
        Ui ui = show(true, p -> {
            p.outlined(() -> {
                p.outlined(() -> p.text("Inside", 20, 10, 160, WHITE));
                p.text("After", 20, 20, 160, WHITE);
                p.text("Large", 20, 30, 160, WHITE, WHITE, 2);
            });
            p.text("Outside", 20, 50, 160, WHITE);
        });
        assertEquals(List.of("Inside 3", "After 3", "Large 3", "Outside 0"), ui.labels().stream().map(label -> label.text() + " " + label.outline()).toList());
    }

    @Test
    void anOutlineFadesWithItsText() throws IOException {
        for (int color : new int[] {0x00FFFFFF, 0x40FFFFFF, WHITE}) {
            Ui ui = show(false, p -> p.outlined(() -> p.bold("Bold", 20, 20, 160, color)));
            int letters = 0;
            for (int i = 0; i < ui.quads.count(); i++) if ((ui.quads.flags(i) & 7) == Quads.GLYPH) {
                assertEquals(color >>> 24, ui.quads.color(i, 0) >>> 24);
                letters++;
            }
            assertTrue(letters >= 8, letters + " letters");
        }
    }

    private static void compare(int dot, int[] bare, int[] inked, int[] outlined) {
        int wide = WIDE * dot, black = 0, white = 0;
        for (int y = dot; y < TALL * dot - dot; y++) for (int x = dot; x < wide - dot; x++) {
            int at = y * wide + x;
            boolean ink = inked[at] != bare[at], near = false;
            for (int i = 0; i < 9; i++) near |= inked[at + (i / 3 - 1) * dot * wide + (i % 3 - 1) * dot] != bare[at + (i / 3 - 1) * dot * wide + (i % 3 - 1) * dot];
            int wanted = ink ? inked[at] : near ? 0 : bare[at];
            assertEquals(wanted, outlined[at], "at " + x + ", " + y);
            if (ink) white++;
            else if (near) black++;
        }
        assertTrue(white > 100 * dot * dot && black > 200 * dot * dot, white + " white and " + black + " black pixels");
    }
}
