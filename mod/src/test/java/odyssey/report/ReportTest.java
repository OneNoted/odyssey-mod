package odyssey.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import odyssey.Screen;
import odyssey.preview.Errands;
import odyssey.preview.Preview.Stage;
import odyssey.ui.Key;
import odyssey.ui.Paint.Label;
import org.junit.jupiter.api.Test;

final class ReportTest implements ReportView.Desk {
    private String sent = "";
    private Set<String> names = Set.of();
    private Consumer<String> answer;
    private boolean live = true, closed;
    private Stage stage;

    @Override public List<ReportView.File> files() { return Errands.desk(true).files(); }
    @Override public boolean live() { return live; }
    @Override public void close() { closed = true; }
    @Override public void send(String text, Set<String> names, Consumer<String> answer) {
        sent = text;
        this.names = names;
        this.answer = answer;
    }

    private void open(String text) throws Exception {
        stage = Screen.stage(2, true);
        stage.ui.open(new ReportView(this, text), 0);
        look();
    }

    private List<String> look() {
        stage.ui.frame(1, 960, 540, 2, true, true);
        return stage.ui.labels().stream().map(Label::text).toList();
    }

    private void keys(Key... keys) { for (Key key : keys) { stage.ui.key(key, false, false); look(); } }

    private void type(String text) {
        stage.ui.type(text);
        look();
    }

    @Test
    void aReportNeedsWordsAndAConnection() throws Exception {
        open("");
        stage.press("Send");
        assertEquals("", sent, "nothing to say yet");
        type("The map is black");
        live = false;
        look();
        stage.press("Send");
        assertEquals("", sent, "not connected");
        live = true;
        look();
        stage.press("Crash report").press("Send");
        assertEquals("The map is black", sent);
        assertEquals(Set.of("latest.log"), names, "what is switched off stays here");
    }

    @Test
    void aRefusalKeepsTheWordsAndASecondTryWorks() throws Exception {
        open("The map is black");
        stage.press("Send");
        answer.accept("The report wasn't sent. Try again.");
        assertTrue(look().containsAll(List.of("The map is black", "The report wasn't sent. Try again.")));
        stage.press("Send");
        answer.accept(null);
        assertTrue(look().contains("Report sent") && !look().contains("The map is black"));
        stage.press("Done");
        assertTrue(closed);
    }

    @Test
    void theTextHasLinesAndTheArrowsMoveBetweenThem() throws Exception {
        open("");
        type("first");
        keys(Key.ENTER);
        type("second");
        keys(Key.UP, Key.END);
        type(" line");
        keys(Key.DOWN, Key.HOME);
        type("the ");
        assertTrue(look().containsAll(List.of("first line", "the second")), look().toString());
        keys(Key.END);
        type(" " + "long words ".repeat(20));
        assertTrue(look().stream().filter(text -> text.contains("long words")).count() > 1, "long lines wrap");
        keys(Key.ALL, Key.DELETE);
        type("a\uD83D\uDE00");
        keys(Key.ENTER);
        type("bc");
        keys(Key.UP);
        type("!");
        assertTrue(look().contains("a!\uD83D\uDE00"), "the caret never stands inside an emoji");
        keys(Key.ALL, Key.DELETE);
        assertFalse(look().contains("first line"));
        type("first\nsecond");
        for (Key key : new Key[] {Key.ALL, Key.DELETE, Key.END, Key.DOWN}) stage.ui.key(key, false, false);
        stage.ui.type("keys between two pictures");
        assertTrue(look().contains("keys between two pictures"));
        keys(Key.ALL, Key.DELETE);
        type("x".repeat(ReportView.LONGEST + 50));
        stage.press("Send");
        assertEquals(ReportView.LONGEST, sent.length());
    }
}
