package odyssey.preview;

import odyssey.ui.Node;
import odyssey.ui.Parts;
import odyssey.ui.Theme;
import odyssey.ui.Ui;

final class MarksView implements Ui.View {
    @Override
    public String title() { return "Marks"; }

    @Override
    public Node build(Ui ui) {
        Parts parts = new Parts(ui);
        Node bodies = Node.row().gap(14), marks = Node.row().gap(12);
        for (int i = 0; i < 6; i++) {
            if (i < 3) bodies.with(parts.body(i, 48, 76, 1));
            marks.with(Node.row(Node.text("Name", Theme.TEXT), parts.mark(i)).gap(4));
        }
        return parts.window(448, 248, parts.tabs().at(10, 6), bodies.at(60, 60), marks.at(16, 160), Node.row(parts.shards(20, false), parts.shards(540, false), parts.shards(12400, false)).gap(14).at(16, 190));
    }
}
