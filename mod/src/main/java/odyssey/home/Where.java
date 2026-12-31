package odyssey.home;

import odyssey.net.Standing;
import odyssey.ui.Icon;
import odyssey.ui.Node;
import odyssey.ui.Parts;
import odyssey.ui.Theme;
import odyssey.ui.Ui;

public record Where(String title, String more) {
    public static Where of(Door.Now now) {
        return switch (now.standing()) {
            case OFF -> new Where("Guild chat is off", "");
            case AWAY -> new Where("Join Wynncraft", "");
            case CONNECTING -> new Where("Signing you in", "");
            case UNREACHABLE -> new Where("Can't connect", "");
            case REFUSED -> new Where("Sign-in failed", "");
            case SESSION -> new Where("Session expired", "Restart the game");
            case OUTDATED -> new Where("Update needed", "");
            case NOT_LINKED -> new Where("Link your account", "Run /link in Discord");
            case NOT_INVITED -> now.ended() != null ? new Where("", now.ended())
                : now.data().access() != null && now.data().access().person() == null ? new Where("No access right now", "")
                : new Where("You need an invitation", "Ask a member");
            case CONNECTED -> new Where("Connected", "");
        };
    }

    public static Node instead(Ui ui, Door door, boolean waiting, Where none) {
        Door.Now now = door.now();
        if (!now.known() || !now.live()) return of(now).block(ui, door);
        return waiting ? Node.column(new Parts(ui).loading()) : none.block(ui, door);
    }

    public Node block(Ui ui, Door door) {
        Parts parts = new Parts(ui);
        Theme t = ui.theme();
        Standing standing = door.now().standing();
        return Node.column(Node.space(), title.isEmpty() ? null : Node.text(title, Theme.TEXT).scale(2).key("title").says(title, "Notice", "", more),
            more.isEmpty() ? null : Node.words(more, t.soft).center(),
            standing == Standing.NOT_LINKED && door.invited() ? parts.button("Open Discord", Icon.OPEN, Parts.Kind.MAIN, door::open) : null,
            standing == Standing.OFF ? parts.button("Turn on", null, Parts.Kind.MAIN, door::join) : null, Node.space()).center().gap(8).key("outside");
    }

    public static Node foot(Ui ui, Door door) {
        Door.Now now = door.now();
        if (now.live() || now.since() == null) return null;
        Theme t = ui.theme();
        String said = of(now).title;
        return Node.row(Node.text(said, t.b), Node.space(), Node.text(now.since(), t.quiet)).pad(16, 0).fill().key("foot").says(said, "Notice", now.since(), "");
    }

    public static void foot(Node window, Ui ui, Door door) {
        Node foot = foot(ui, door);
        if (foot != null) window.with(foot.at(0, 236).size(448, 7));
    }
}
