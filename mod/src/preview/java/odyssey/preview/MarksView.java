package odyssey.preview;

import odyssey.ui.Kit;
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
        Node bodies = Node.row().gap(14);
        for (int i = 0; i < 6; i++) bodies.with(parts.body(i, 48, 76, 1));
        return parts.window(bodies.at(16, 60), Node.row(Kit.edels(ui, 20, "", Theme.TEXT, 1), Kit.edels(ui, 540, "", Theme.TEXT, 1), Kit.edels(ui, 12400, "", Theme.TEXT, 1)).gap(14).at(16, 190));
    }
}
