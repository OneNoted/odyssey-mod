package odyssey.settings;

import java.util.List;
import java.util.Locale;
import odyssey.map.WorldMap;
import odyssey.ui.Edit;
import odyssey.ui.Icon;
import odyssey.ui.Node;
import odyssey.ui.Parts;
import odyssey.ui.Theme;
import odyssey.ui.Ui;

public final class SettingsView implements Ui.View {
    private final Runnable play, arrange;
    private final Edit search = new Edit(24, text -> {});
    private String group = "Pings";
    private boolean sure;
    private Setting<String> open;
    private Node opened;
    private Ui ui;

    public SettingsView(Runnable play) { this(play, () -> {}, ""); }

    public SettingsView(Runnable play, Runnable arrange, String about) {
        this.play = play;
        this.arrange = arrange;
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
        Node[] rows = Settings.all().stream().filter(setting -> find.isEmpty() ? setting.group.equals(group) : hit(setting, find)).map(setting -> row(parts, theme, setting, find)).toArray(Node[]::new);
        Node list = rows.length == 0 ? Node.column(Node.text("Nothing found", theme.quiet)).pad(10, 8) : parts.list(-1, rows);
        Node side = Node.column(parts.field("search", "Search", Icon.SEARCH, 98, search, "").fill(), groups(parts, find)).gap(8);
        Node page = parts.page(null, parts.split(side, list.key(find.isEmpty() ? group : "found")), parts.help());
        return open == null ? page : page.with(parts.menu(88, open.kind.options(), open.get(), this::pick).drops(opened));
    }

    private Node groups(Parts parts, String find) {
        List<String> names = Settings.all().stream().map(setting -> setting.group).distinct().toList();
        return parts.list(find.isEmpty() ? names.indexOf(group) : -1, names.stream().map(name -> parts.entry(name, find.isEmpty() && name.equals(group), find.isEmpty() || Settings.all().stream().anyMatch(setting -> setting.group.equals(name) && hit(setting, find)), () -> {
            group = name;
            sure = false;
            search.set("");
        })).toArray(Node[]::new)).fill();
    }

    private Node row(Parts parts, Theme theme, Setting<?> setting, String find) {
        Node control = control(parts, setting).key("control");
        if (setting == open) opened = control;
        String lock = setting.locked();
        if (lock != null) control.lock(lock);
        int at = find.isEmpty() ? -1 : setting.label.toLowerCase(Locale.ROOT).indexOf(find);
        Node label = Node.text(setting.label, lock != null ? theme.quiet : theme.soft).paint(p -> {
            if (at >= 0) p.line(p.width(setting.label.substring(0, at)), 9, p.width(setting.label.substring(at, at + find.length())), 1);
        });
        Node more = setting == Settings.PING_SOUND ? parts.key(Icon.PLAY, "Play", false, play) : setting == Settings.HUD ? parts.button("Arrange", null, Parts.Kind.PLAIN, arrange) : setting == Settings.MAP_PAINT && WorldMap.paints() ? forget(parts)
            : setting.kind instanceof Setting.Range range && range.unit().isEmpty() ? Node.text(setting.shown(), theme.quiet) : null;
        return Node.row(label, Node.space(), more, control).gap(6).center().pad(8, 0).height(25).fill().key(setting.key).twin(control);
    }

    private Node forget(Parts parts) {
        return parts.button(sure ? "Forget it all" : "Forget", null, sure ? Parts.Kind.DANGER : Parts.Kind.PLAIN, () -> {
            if (sure) WorldMap.forget();
            sure = !sure;
        });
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
