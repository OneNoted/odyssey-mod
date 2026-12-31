package odyssey.preview;

import odyssey.ui.Edit;
import odyssey.ui.Icon;
import odyssey.ui.Node;
import odyssey.ui.Parts;
import odyssey.ui.Theme;
import odyssey.ui.Ui;

public final class PartsView implements Ui.View {
    @Override
    public String title() { return "Parts"; }

    @Override
    public Node build(Ui ui) {
        Parts parts = new Parts(ui);
        Edit full = new Edit(32, text -> {});
        full.set("quiet hours");
        Edit wrong = new Edit(32, text -> {});
        wrong.set("@def ence");
        Node buttons = Node.row(parts.button("Save", Icon.TICK, Parts.Kind.MAIN, () -> {}), parts.button("Copy link", null, Parts.Kind.PLAIN, () -> {}),
            parts.button("Unlink", Icon.CLOSE, Parts.Kind.DANGER, () -> {}), parts.button("Locked", null, Parts.Kind.PLAIN, () -> {}).lock("Not yet"), parts.key(Icon.PLAY, "Play", false, () -> {})).gap(10);
        Node switches = Node.row(parts.toggle("On", "", true, on -> {}), parts.toggle("Off", "", false, on -> {}), Node.space().width(6),
            parts.toggle("Locked", "", true, on -> {}).lock("Locked"), parts.slider("Volume", "", 84, .6, "60%", .1, v -> {}), parts.select("Sound", "", 88, "Two bells", () -> {}, way -> {})).gap(14).center();
        Node fields = Node.row(parts.field("empty", "Search", Icon.SEARCH, 98, new Edit(8, text -> {}), ""), parts.field("full", "Search", Icon.SEARCH, 98, full, ""),
            parts.field("wrong", "Name", null, 98, wrong, "One word only")).gap(10);
        Node more = Node.row(parts.button("Saving", Icon.TICK, Parts.Kind.MAIN, () -> {}).busy(), parts.meter(5, .64, false).width(120), parts.loading().width(98)).gap(14).center();
        Node notices = Node.row(parts.notice(Icon.WARN, 0xFFFFC77D, "Reconnecting", "", 160, () -> {}), parts.notice(Icon.CLOSE, Theme.DANGER, "Not sent", "Try again", 160, () -> {})).gap(10);
        return parts.window(448, 248, parts.tabs().at(10, 6),
            Node.row(Node.text("Level 20", Theme.TEXT).scale(2), Node.text("Bold for what matters", Theme.TEXT).bold()).gap(20).center().at(16, 36),
            Node.column(buttons, switches, fields).gap(10).at(16, 62), more.at(16, 156), notices.at(16, 208));
    }
}
