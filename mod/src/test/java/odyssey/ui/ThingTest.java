package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import odyssey.Screen;
import odyssey.preview.Letters;
import odyssey.preview.Preview;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

final class ThingTest {
    private static final int WIDE = 480, TALL = 270, PAPER = 0xFF3080C0, ROOM = 24, COLUMNS = 16;

    @ParameterizedTest
    @EnumSource(Thing.class)
    void itsRowsAreWellFormed(Thing thing) throws IOException {
        String source = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/odyssey/ui/Thing.java"));
        if (thing.name().startsWith("ARROW_") && thing != Thing.ARROW_NORTHEAST) return;
        String[] rows = source.split("    " + thing.name() + "\\(\"", 2)[1].split("\"", 2)[0].split("\\|");
        assertTrue(thing.wide <= Thing.MOST && thing.tall <= Thing.MOST, thing + " is " + thing.wide + " by " + thing.tall);
        assertEquals(thing.tall, rows.length);
        for (int y = 0; y < rows.length; y++) {
            assertEquals(thing.wide, rows[y].length(), "row " + y);
            for (int x = 0; x < thing.wide; x++) {
                assertEquals(rows[y].charAt(x) != '.', thing.color(x, y) != 0, "'" + rows[y].charAt(x) + "' has no colour, at " + x + ", " + y);
                boolean open = thing.color(x - 1, y) == 0 || thing.color(x + 1, y) == 0 || thing.color(x, y - 1) == 0 || thing.color(x, y + 1) == 0;
                if (thing.color(x, y) != 0 && open) assertEquals('#', rows[y].charAt(x), "the dark line is open at " + x + ", " + y);
            }
        }
    }

    @Test
    void anArrowPointsWhereItsNumberSays() {
        for (int eighth = 0; eighth < 8; eighth++) {
            Thing drawn = Thing.arrow(eighth & 1), turned = Thing.arrow(eighth);
            for (int y = 0; y < drawn.tall; y++) for (int x = 0; x < drawn.wide; x++) {
                int[] at = switch (eighth / 2) {
                    case 0 -> new int[] {x, y};
                    case 1 -> new int[] {drawn.tall - 1 - y, x};
                    case 2 -> new int[] {drawn.wide - 1 - x, drawn.tall - 1 - y};
                    default -> new int[] {y, drawn.wide - 1 - x};
                };
                assertEquals(drawn.color(x, y), turned.color(at[0], at[1]), turned + " at " + x + ", " + y);
            }
        }
        assertEquals(Thing.ARROW_WEST, Thing.arrow(-2));
    }

    @Test
    void noneCoversAnotherOnTheSheet() {
        Set<Integer> taken = new HashSet<>();
        for (Thing thing : Thing.values()) for (int edge = Thing.PLAIN; edge <= Thing.BARE; edge++) for (int y = 0; y < Thing.MOST + 2; y++) for (int x = 0; x < Thing.MOST + 2; x++) {
            int left = thing.left(edge) + x, top = thing.top(edge) + y;
            assertTrue(left < Thing.WIDE && top >= Thing.TOP && top < Thing.TALL, thing + " leaves the sheet");
            assertTrue(taken.add(top * Thing.WIDE + left), thing + " covers another one");
        }
    }

    private static int[] draw(int dot, boolean contrast, Consumer<Paint> paint) throws IOException {
        Letters letters = Screen.letters();
        Preview.Stage stage = Screen.stage(dot, true);
        stage.ui.theme(new Theme(0xFF4F7DF3, 0xFFC4D7FF, contrast));
        stage.ui.open(Screen.view(ui -> Node.stack().size(WIDE, TALL).paint(paint)), 0);
        stage.frame(1);
        ByteBuffer pixels = Screen.gl().draw(stage.ui, WIDE * dot, TALL * dot, false);
        int[] out = new int[WIDE * TALL * dot * dot];
        for (int y = 0; y < TALL * dot; y++) for (int x = 0; x < WIDE * dot; x++) {
            int from = ((TALL * dot - 1 - y) * WIDE * dot + x) * 4;
            out[y * WIDE * dot + x] = (pixels.get(from) & 255) << 16 | (pixels.get(from + 1) & 255) << 8 | pixels.get(from + 2) & 255;
        }
        return out;
    }

    private static int left(Thing thing) { return 20 + thing.ordinal() % COLUMNS * ROOM; }
    private static int top(Thing thing) { return 20 + thing.ordinal() / COLUMNS * ROOM; }

    private static int wanted(int x, int y, boolean lined) {
        for (Thing thing : Thing.values()) {
            int dx = x - left(thing), dy = y - top(thing);
            if (thing.color(dx, dy) != 0) return thing.color(dx, dy, Thing.PLAIN) & 0xFFFFFF;
            if (lined && (thing.color(dx - 1, dy) | thing.color(dx + 1, dy) | thing.color(dx, dy - 1) | thing.color(dx, dy + 1)) != 0) return 0xF6F6F7;
        }
        return PAPER & 0xFFFFFF;
    }

    private static void compare(int[] pixels, int dot, boolean lined) {
        for (int y = 0; y < TALL * dot; y++) for (int x = 0; x < WIDE * dot; x++) assertEquals(Integer.toHexString(wanted(x / dot, y / dot, lined)), Integer.toHexString(pixels[y * WIDE * dot + x]), "at " + x + ", " + y);
    }

    @Test
    void fromThreeDotsUpTheDarkEdgeIsGoneAndTheEyesStay() throws IOException {
        int[] pixels = draw(1, false, p -> {
            p.pixels(0, 0, WIDE, TALL).fill(PAPER);
            p.thing(Thing.RAID, 30, 30, 1, 3);
        });
        assertEquals("0 0 ff1b1830", "%x %x %x".formatted(Thing.RAID.color(1, 0, Thing.BARE), Thing.RAID.color(0, 1, Thing.BARE), Thing.RAID.color(3, 5, Thing.BARE)));
        for (int y = 0; y < Thing.RAID.tall * 3; y++) for (int x = 0; x < Thing.RAID.wide * 3; x++) {
            int color = Thing.RAID.color(x / 3, y / 3, Thing.BARE);
            assertEquals(Integer.toHexString((color == 0 ? PAPER : color) & 0xFFFFFF), Integer.toHexString(pixels[(30 + y) * WIDE + 30 + x]), "at " + x + ", " + y);
        }
    }

    @ParameterizedTest
    @CsvSource({"1,1", "2,.37", "3,2.6", "5,1.13"})
    void andOnTheMapWithALightLineAtEveryZoom(int dot, float near) throws IOException {
        Chart chart = new Chart(new Lens() {
            @Override
            protected void aim(float now, boolean still, int dot) { zoom = near; }
        });
        chart.box(0, 0, 0, 0, WIDE * dot, TALL * dot).fill(PAPER);
        for (Thing thing : Thing.values()) {
            int x = thing.ordinal() * 7, y = thing.ordinal() * 3;
            chart.thing(x, y, thing, left(thing) * dot - (int) Math.floor(x * near + .5), top(thing) * dot - (int) Math.floor(y * near + .5), dot, Theme.WHITE);
        }
        compare(draw(dot, false, p -> p.chart(chart, 0, 0, WIDE, TALL)), dot, true);
    }

    @Test
    void highContrastShowsTheMark() throws IOException {
        int[] pixels = draw(2, true, p -> {
            p.pixels(0, 0, WIDE * 2, TALL * 2).fill(0xFF000000);
            for (Thing thing : Thing.values()) p.thing(thing, left(thing), top(thing));
        });
        for (Thing thing : Thing.values()) {
            Set<Integer> colors = new HashSet<>();
            for (int y = 0; y < thing.tall * 2; y++) for (int x = 0; x < thing.wide * 2; x++) colors.add(pixels[(top(thing) * 2 + y) * WIDE * 2 + left(thing) * 2 + x]);
            assertEquals(Set.of(0, 0xFFFFFF), colors, thing.name());
        }
    }
}
