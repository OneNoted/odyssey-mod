package odyssey.preview;

import java.util.Locale;
import odyssey.ui.Node;
import odyssey.ui.Parts;
import odyssey.ui.Theme;
import odyssey.ui.Thing;
import odyssey.ui.Ui;

final class ThingsView implements Ui.View {
    private static final int ROWS = 13, ROW = 16, COLUMN = 84;

    @Override
    public String title() { return "Things"; }

    @Override
    public Node build(Ui ui) {
        Parts parts = new Parts(ui);
        Node window = parts.window(448, 248, parts.tabs().at(10, 6));
        for (Thing thing : Thing.values()) {
            String name = thing.name().charAt(0) + thing.name().substring(1).toLowerCase(Locale.ROOT).replace('_', ' ');
            window.with(Node.stack().size(COLUMN, 16).at(16 + thing.ordinal() / ROWS * COLUMN, 34 + thing.ordinal() % ROWS * ROW).paint(p -> {
                p.thing(thing, (16 - thing.wide) / 2, (16 - thing.tall) / 2);
                p.text(name, 21, 5, COLUMN - 23, Theme.TEXT);
            }));
        }
        return window;
    }
}
