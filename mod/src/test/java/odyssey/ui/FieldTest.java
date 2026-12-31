package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import odyssey.preview.Letters;
import odyssey.preview.Preview;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

final class FieldTest {
    private static final int DOT = 2;

    private record Letter(int x, int y, int wide, int from, int color) {}

    private static List<Letter> letters(String text, Function<String, List<Edit.Span>> known) throws IOException {
        Preview.Stage stage = new Preview.Stage(Letters.own(), DOT, 0xFF4F7DF3, 0xFFC4D7FF, true);
        Edit edit = new Edit(80, typed -> {}).known(known);
        edit.set(text);
        stage.ui.open(new Ui.View() {
            @Override
            public String title() { return "Test"; }
            @Override
            public Node build(Ui ui) { return Node.stack(new Parts(ui).field("query", "Search", null, 120, edit, "").at(0, 0)).size(200, 40); }
        }, 0);
        stage.frame(1);
        Quads q = stage.ui.quads;
        List<Letter> out = new ArrayList<>();
        for (int i = 0; i < q.count(); i++) if ((q.flags(i) & 7) == Quads.GLYPH) out.add(new Letter(q.left(i), q.top(i), q.width(i), q.color(i, 1), q.color(i, 0)));
        return out;
    }

    private static List<Edit.Span> filters(String text) {
        List<Edit.Span> out = new ArrayList<>();
        var words = java.util.regex.Pattern.compile("bow|lvl>\\d+").matcher(text);
        while (words.find()) out.add(new Edit.Span(words.start(), words.end()));
        return out;
    }

    @ParameterizedTest
    @ValueSource(strings = {"am bow lvl>10", "bow", "lvl>10 am", "some much longer words before the bow with lvl>105 at its end"})
    void knownWordsOnlyChangeTheirColour(String text) throws IOException {
        List<Letter> plain = letters(text, all -> List.of()), known = letters(text, FieldTest::filters);
        int blue = new Theme(0xFF4F7DF3, 0xFFC4D7FF, false).b, marked = 0;
        assertEquals(plain.size(), known.size());
        for (int i = 0; i < plain.size(); i++) {
            Letter was = plain.get(i), now = known.get(i);
            assertEquals(new Letter(was.x, was.y, was.wide, was.from, now.color), now);
            assertTrue(now.color == Theme.TEXT || now.color == blue);
            if (now.color == blue) marked++;
        }
        String seen = text.replace(" ", "");
        seen = seen.substring(seen.length() - plain.size());
        assertEquals(filters(seen).stream().mapToInt(span -> span.to() - span.from()).sum(), marked);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 5, 16, 24, 40})
    void aFieldOfAnyWidthCanBeDrawn(int wide) throws IOException {
        for (String typed : new String[] {"", "mythic bow"}) {
            Preview.Stage stage = new Preview.Stage(Letters.own(), DOT, 0xFF4F7DF3, 0xFFC4D7FF, true);
            Edit edit = new Edit(80, text -> {});
            edit.set(typed);
            stage.ui.open(new Ui.View() {
                @Override
                public String title() { return "Test"; }
                @Override
                public Node build(Ui ui) { return Node.stack(new Parts(ui).field("query", "Search", Icon.SEARCH, wide, edit, "", "9,695")).size(280, 40); }
            }, 0);
            stage.frame(1);
        }
    }

    @Test
    void theHintGivesWayBeforeTheNumber() throws IOException {
        List<String> seen = new ArrayList<>();
        for (int wide = 260; wide >= 0; wide--) {
            int w = wide;
            Preview.Stage stage = new Preview.Stage(Letters.own(), DOT, 0xFF4F7DF3, 0xFFC4D7FF, true);
            stage.ui.open(new Ui.View() {
                @Override
                public String title() { return "Test"; }
                @Override
                public Node build(Ui ui) { return Node.stack(new Parts(ui).field("query", "Search, or try this", null, w, new Edit(80, typed -> {}), "", "9,695")).size(280, 40); }
            }, 0);
            stage.ui.frame(1, 960, 540, DOT, true, true);
            String now = String.join("|", stage.ui.labels().stream().map(Paint.Label::text).filter(text -> !text.isEmpty()).toList());
            if (seen.isEmpty() || !seen.getLast().equals(now)) seen.add(now);
        }
        assertEquals(List.of("9,695|Search, or try this", "9,695|Search", "9,695", ""), seen);
    }
}
