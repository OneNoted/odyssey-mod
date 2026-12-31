package odyssey.preview;

import odyssey.ui.Node;
import odyssey.ui.Parts;
import odyssey.ui.Ui;

public final class ListView implements Ui.View {
    @Override
    public String title() { return "List"; }

    @Override
    public Node build(Ui ui) {
        Node list = Node.column().at(16, 36).size(416, 180).gap(2).scroll();
        for (int i = 1; i <= 16; i++) {
            String name = "Row " + i;
            Node row = Node.stack().size(406, 24).key(name).act(() -> {}).says(name, "Row", "", "");
            list.with(row.paint(p -> {
                Parts.fill(ui, p, row);
                p.text(name, 10, 8, 200, ui.theme().soft);
            }));
        }
        return new Parts(ui).window(448, 248, new Parts(ui).tabs().at(10, 6), list);
    }
}
