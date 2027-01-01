package odyssey.settings;

import java.util.List;
import java.util.Locale;
import odyssey.ui.Edit;
import odyssey.ui.Icon;
import odyssey.ui.Node;
import odyssey.ui.Parts;
import odyssey.ui.Kit;
import odyssey.ui.Theme;
import odyssey.ui.Thing;
import odyssey.ui.Ui;

public final class SettingsView implements Ui.View {
    private final Runnable play, arrange, report;
    private final Edit search = new Edit(24, text -> {});
    private Setting<String> open;
    private Node opened;
    private Ui ui;

    public SettingsView(Runnable play) { this(play, () -> {}, () -> {}, ""); }

    public SettingsView(Runnable play, Runnable arrange, Runnable report, String about) {
        this.play = play;
        this.arrange = arrange;
        this.report = report;
        search.set(about);
    }

    @Override
    public String title() { return "Settings"; }

    @Override
    public String typing() { return "search"; }

    @Override
    public boolean escape() {
        if (open != null) shut();
        else if (search.text().isEmpty()) return false;
        else search.set("");
        return true;
    }

    @Override
    public Node build(Ui ui) {
        this.ui = ui;
        Parts parts = new Parts(ui);
        Theme theme = ui.theme();
        String find = search.text().strip().toLowerCase(Locale.ROOT);
        Node[] found = find.isEmpty() ? new Node[0] : Settings.all().stream().filter(setting -> hit(setting, find)).map(setting -> row(parts, theme, setting, find)).toArray(Node[]::new);
        Node list = Node.column().gap(4).fill();
        if (!find.isEmpty()) list.with(found.length == 0 ? Node.row(Node.text("Nothing found", theme.bare)).pad(8, 8) : Kit.pane(Node.column(hovering(found)).pad(2, 3).fill()));
        else for (String name : Settings.all().stream().map(setting -> setting.group).distinct().toList()) {
            List<Setting<?>> mine = Settings.all().stream().filter(setting -> setting.group.equals(name)).toList();
            boolean on = unfolded.contains(name);
            Node head = Node.row(parts.thing(sign(name), 1, 1), Node.text(name, Theme.WHITE).bold(), Node.space(), Node.text("" + mine.size(), theme.quiet), Kit.turn(on)).gap(9).center().pad(7, 0).height(22).fill();
            Node card = Kit.pane(Node.column().fill());
            list.with(card.with(Kit.open(ui, head.key("group " + name).says(name, "Group", on ? "open" : "", "").act(() -> {
                if (!unfolded.remove(name)) unfolded.add(name);
            }), false)));
            if (on) card.with(hovering(mine.stream().map(setting -> row(parts, theme, setting, "")).toArray(Node[]::new))).with(Node.stack().height(2));
        }
        Node field = parts.field("search", "Search", Icon.SEARCH, 190, search, "");
        Node page = parts.page(null, Node.column(Node.row(field, Node.space(), parts.button("Report a bug", null, Parts.Kind.PLAIN, report)).center().fill(), list.scroll().rail(-9).grow(1).key(find.isEmpty() ? "all" : "found")).gap(8), null);
        return open == null ? page : page.with(parts.menu(88, open.kind.options(), open.get(), this::pick).drops(opened));
    }

    private static Thing sign(String group) {
        return switch (group) {
            case "Chat" -> Thing.CHAT;
            case "Pings" -> Thing.BELL;
            case "HUD" -> Thing.DISCOVERY;
            case "World" -> Thing.TRAVEL;
            case "Items" -> Thing.CHEST;
            case "Looks" -> Thing.JEWELING;
            default -> Thing.UPGRADER;
        };
    }

    private Node[] hovering(Node[] rows) {
        for (Node row : rows) Kit.open(ui, row, false);
        return rows;
    }

    private final java.util.Set<String> unfolded = new java.util.HashSet<>(List.of("Pings"));

    private Node row(Parts parts, Theme theme, Setting<?> setting, String find) {
        Node control = control(parts, setting).key("control");
        if (setting == open) opened = control;
        String lock = setting.locked();
        if (lock != null) control.lock(lock);
        int at = find.isEmpty() ? -1 : setting.label.toLowerCase(Locale.ROOT).indexOf(find);
        int plain = lock != null ? theme.quiet : theme.soft;
        Node label = at < 0 ? Node.text(setting.label, plain) : Node.stack().size(ui.type().width(setting.label, false), 7).paint(p -> {
            String match = setting.label.substring(at, at + find.length());
            int left = p.width(setting.label.substring(0, at)), wide = p.width(match);
            p.box(left - 1, -2, wide + 1, 11).fill(theme.contrast ? theme.track : theme.line);
            p.text(setting.label.substring(0, at), 0, 0, left, plain);
            p.text(match, left, 0, wide, Theme.WHITE);
            p.text(setting.label.substring(at + find.length()), left + wide, 0, p.width(setting.label), plain);
        });
        Node more = setting == Settings.PING_SOUND ? parts.key(Icon.PLAY, "Play", false, play) : setting == Settings.HUD ? parts.button("Arrange", null, Parts.Kind.PLAIN, arrange) : setting.kind instanceof Setting.Range range && range.unit().isEmpty() ? Node.text(setting.shown(), theme.quiet) : null;
        return Node.row(find.isEmpty() ? Node.stack().width(16) : Node.stack(parts.thing(sign(setting.group), 1, 1)).width(16), label, Node.space(), more, control).gap(6).center().pad(6, 0).height(22).fill().key(setting.key).twin(control);
    }

    @SuppressWarnings("unchecked")
    private Node control(Parts parts, Setting<?> setting) {
        return switch (setting.kind) {
            case Setting.Toggle toggle -> parts.toggle(setting.label, setting.help, (Boolean) setting.get(), ((Setting<Boolean>) setting)::set);
            case Setting.Range range -> {
                Setting<Integer> number = (Setting<Integer>) setting;
                double span = range.max() - range.min();
                yield parts.slider(setting.label, setting.help, 84, (number.get() - range.min()) / span, setting.shown(), range.step() / span,
                    value -> number.set(range.min() + (int) Math.round(value * span / range.step()) * range.step()));
            }
            case Setting.Kept kept -> throw new IllegalStateException(setting.key + " has no control");
            case Setting.Choice choice -> {
                Setting<String> word = (Setting<String>) setting;
                List<String> options = choice.options();
                yield parts.select(setting.label, setting.help, 88, word.get(), () -> show(word),
                    way -> word.set(options.get(Math.clamp(options.indexOf(word.get()) + way, 0, options.size() - 1))));
            }
        };
    }

    private void show(Setting<String> setting) {
        open = setting;
        ui.focusNext(setting.get());
    }

    private void pick(String value) {
        open.set(value);
        shut();
    }

    private void shut() {
        ui.focusNext("control", open.key);
        open = null;
    }

    private static boolean hit(Setting<?> setting, String find) { return setting.label.toLowerCase(Locale.ROOT).contains(find); }
}
