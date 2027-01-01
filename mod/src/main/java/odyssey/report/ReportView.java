package odyssey.report;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import odyssey.ui.Edit;
import odyssey.ui.Kit;
import odyssey.ui.Node;
import odyssey.ui.Parts;
import odyssey.ui.Theme;
import odyssey.ui.Thing;
import odyssey.ui.Ui;

public final class ReportView implements Ui.View {
    public record File(String name, String label, String about, Thing thing) {}

    public interface Desk {
        List<File> files();
        boolean live();
        void send(String text, Set<String> names, Consumer<String> answer);
        void close();
    }

    public static final int LONGEST = 1500;
    private static final int ROWS = 6, WIDE = 420;
    private final Desk desk;
    private final List<File> files;
    private final Set<String> chosen = new HashSet<>();
    private final Edit words = new Edit(LONGEST, text -> {}).lines();
    private static final String OFFLINE = "Not connected", BLANK = "Say what went wrong first";
    private String trouble = "", said = "";
    private boolean busy, sent, live;

    public ReportView(Desk desk, String text) {
        this.desk = desk;
        files = desk.files();
        for (File file : files) chosen.add(file.name());
        words.set(text.length() > LONGEST ? text.substring(0, LONGEST) : text);
    }

    @Override
    public String title() { return "Report a bug"; }

    @Override
    public String typing() { return sent ? "" : "words"; }

    @Override
    public boolean stale() { return live != desk.live(); }

    @Override
    public Node build(Ui ui) {
        live = desk.live();
        Parts parts = new Parts(ui);
        Theme t = ui.theme();
        if (sent) return parts.page(null, Node.column(Node.space(), parts.thing(Thing.BUG, 3, 1), Node.text("Report sent", Theme.TEXT).scale(2).key("title").says("Report sent", "Notice", "", ""),
            parts.button("Done", null, Parts.Kind.MAIN, desk::close), Node.space()).center().gap(10), null);
        int wide = Math.min(WIDE, ui.wide() - 2 * (Kit.SIDE + Kit.MARGIN));
        Node card = Node.column().fill();
        for (File file : files) card.with(row(ui, parts, t, file));
        Node send = parts.button("Send", null, Parts.Kind.MAIN, () -> send(ui));
        if (!live) send.lock(OFFLINE, this::told);
        else if (busy) send.busy();
        else if (words.text().isBlank()) send.lock(BLANK, this::told);
        else said = "";
        Node body = Node.column(
            Node.row(parts.thing(Thing.BUG, 2, 1), Node.text(title(), Theme.TEXT).scale(2)).gap(8).center(),
            parts.area("words", "What went wrong?", wide, ROWS, words),
            files.isEmpty() ? null : Kit.pane(card),
            Node.row(!said.isEmpty() ? Node.text(said, t.soft) : trouble.isEmpty() ? Node.text(files.isEmpty() ? "" : "Chat gets taken out of the log", t.quiet) : Node.text(trouble, Theme.DANGER), Node.space(), send).center().gap(6).fill()).gap(9).width(wide);
        return parts.page(null, Node.row(Node.space(), body, Node.space()).fill().scroll().rail(-9).grow(1), null);
    }

    private Node row(Ui ui, Parts parts, Theme t, File file) {
        boolean on = chosen.contains(file.name());
        Node toggle = parts.toggle(file.label(), "", on, value -> {
            if (value) chosen.add(file.name());
            else chosen.remove(file.name());
        }).key("toggle " + file.name());
        return Kit.open(ui, Node.row(parts.thing(file.thing(), 1, on ? 1 : .5), Node.text(file.label(), on ? Theme.WHITE : t.soft), Node.text(file.about(), t.quiet), Node.space(), toggle).gap(8).center().pad(7, 0).height(24).fill().key("file " + file.name()).twin(toggle), false);
    }

    private void told(String line) { said = line != null ? line : live ? BLANK : OFFLINE; }

    private void send(Ui ui) {
        busy = true;
        trouble = "";
        desk.send(words.text().strip(), Set.copyOf(chosen), answer -> {
            busy = false;
            sent = answer == null;
            trouble = sent ? "" : answer;
            ui.invalidate();
        });
    }
}
