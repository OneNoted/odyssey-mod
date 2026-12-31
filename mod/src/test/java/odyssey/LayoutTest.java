package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import odyssey.preview.Preview.Stage;
import odyssey.settings.Setting;
import odyssey.settings.Settings;
import odyssey.ui.Node;
import odyssey.ui.Ui;
import org.junit.jupiter.api.Test;

final class LayoutTest {
    private final List<String> seen = new ArrayList<>();

    private Node box(String name, int w, int h) { return Node.stack().size(w, h).paint(mark(name)); }

    private java.util.function.Consumer<odyssey.ui.Paint> mark(String name) { return p -> seen.add(name + " " + p.where()); }

    private List<String> lay(Node node) {
        Stage stage = new Stage(Screen.letters(), 1, Screen.MAIN, Screen.ACCENT, true);
        seen.clear();
        stage.ui.open(new Ui.View() {
            @Override
            public String title() { return "Test"; }

            @Override
            public Node build(Ui ui) { return Node.stack(node.at(0, 0)).size(480, 270); }
        }, 0);
        stage.frame(0);
        return seen;
    }

    @Test
    void rowsShareWhatIsLeftAndKeepTheirGaps() {
        assertEquals(List.of("a 5,3 10x8", "b 17,3 44x12", "c 63,3 88x12", "d 153,3 20x5"),
            lay(Node.row(box("a", 10, 8), box("b", 0, 0).grow(1).height(12), box("c", 0, 0).grow(2).height(12), box("d", 20, 5)).pad(5, 3).gap(2).size(178, 18)));
    }

    @Test
    void columnsCenterAndFitTheirContent() {
        assertEquals(List.of("a 15,0 10x8", "b 0,10 40x6"), lay(Node.column(box("a", 10, 8), box("b", 40, 6)).gap(2).center()));
    }

    @Test
    void longTextGivesWayBeforeControls() {
        assertEquals(List.of("text 0,0 60x7", "end 60,0 20x9"), lay(Node.row(Node.text("A very long name that cannot fit", 0).paint(mark("text")), box("end", 20, 9)).width(80)));
    }

    @Test
    void wordsWrapAndPushDownWhatFollows() {
        int one = Screen.letters().width("Nobody here", false) - 1;
        assertEquals(List.of("words 0,0 " + one + "x7", "end 0,9 10x5"), lay(Node.column(Node.words("Nobody here", 0).paint(mark("words")), box("end", 10, 5)).gap(2).width(200)));
        assertEquals(List.of("words 0,0 " + (one - 1) + "x17", "end 0,19 10x5"), lay(Node.column(Node.words("Nobody here", 0).paint(mark("words")), box("end", 10, 5)).gap(2).width(one - 1)));
    }

    @Test
    void aHeadingThatHasToShrinkStaysInTheMiddle() {
        int one = Screen.letters().width("310M / 950M", false) - 1;
        assertEquals(List.of("text 5,0 " + 2 * one + "x14"), lay(Node.column(Node.text("310M / 950M", 0).scale(3).paint(mark("text"))).center().width(2 * one + 10)));
    }

    @Test
    void whatIsGoneLeavesNoGap() {
        assertEquals(List.of("a 0,0 10x8", "b 0,10 10x8"), lay(Node.column(box("a", 10, 8), null, box("b", 10, 8)).gap(2)));
    }

    @Test
    void tilesFillTheWidthWithAsManyEqualColumnsAsFit() {
        assertEquals(List.of("a 0,0 47x20", "b 51,0 47x20", "c 103,0 47x20", "d 0,24 47x30", "e 51,24 47x30"),
            lay(Node.tiles(40, box("a", 0, 20), box("b", 0, 10), box("c", 0, 10), box("d", 0, 30), box("e", 0, 5)).gap(4).width(150)));
        assertEquals(List.of("a 0,0 30x20", "b 0,24 30x10"), lay(Node.tiles(40, box("a", 0, 20), box("b", 0, 10)).gap(4).width(30)));
    }

    @Test
    void tilesOfOneRowStayAsWideAsTheOthersWouldBe() {
        assertEquals(List.of("a 0,0 48x20"), lay(Node.tiles(40, box("a", 0, 20)).gap(4).width(100)));
    }

    @Test
    void aFixedChildIsPlacedExactly() {
        assertEquals(List.of("a 30,40 10x10"), lay(Node.stack(box("a", 10, 10).at(30, 40)).size(100, 100)));
    }

    @Test
    void everySettingFitsItsRowInAFontThirtyPercentWider() {
        for (Setting<?> setting : Settings.all()) assertTrue(Screen.letters().width(setting.label, false) * 1.3 <= 175, setting.key + " has a label that is too long");
    }
}
