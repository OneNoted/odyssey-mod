package odyssey.chat;

import java.util.List;
import odyssey.Brand;
import odyssey.net.Model;
import odyssey.ui.Node;
import odyssey.ui.Parts;
import odyssey.ui.Theme;
import odyssey.ui.Ui;

public final class ChannelView implements Ui.View {
    private Model.Snapshot snapshot;
    private List<Pings.Match> options;
    private int index, width, height, left, right, top, text, caret;
    private boolean channel, changed;
    private Channel.Status status;

    public void show(boolean channel, Channel.Status status, List<Pings.Match> options, int index, int width, int height, int left, int right, int top, int text, int caret) {
        changed |= this.channel != channel || this.status != status || this.options != options || this.index != index ||
            this.width != width || this.height != height || this.left != left || this.right != right || this.top != top || this.text != text || this.caret != caret;
        this.channel = channel;
        this.status = status;
        this.options = options;
        this.index = index;
        this.width = width;
        this.height = height;
        this.left = left;
        this.right = right;
        this.top = top;
        this.text = text;
        this.caret = caret;
    }

    @Override public String title() { return Brand.NAME; }
    @Override public boolean stale() { return changed || snapshot != Model.current(); }

    @Override public Node build(Ui ui) {
        snapshot = Model.current();
        changed = false;
        int x = left * ui.wide() / width, y = top * ui.high() / height - 1;
        var root = Node.stack().size(ui.wide(), ui.high());
        if (channel) {
            int w = right * ui.wide() / width - x, inset = text * ui.wide() / width - x;
            boolean offline = status == Channel.Status.OFFLINE, guest = status == Channel.Status.GUEST;
            boolean denied = status == Channel.Status.ENDED || status == Channel.Status.DENIED;
            String label = Channel.label(status, snapshot.access() == null ? null : snapshot.access().until(), java.time.Clock.systemDefaultZone());
            int available = w - 2 * inset - ui.type().width(label, false) - 12;
            String count = offline || denied ? "" : count(snapshot, available, value -> ui.type().width(value, false));
            root.with(Node.stack().size(w, 14).at(x, y - 13).key("channel").paint(p -> {
                p.box(0, 0, w, 13).cut(2).fill(p.theme.ink);
                p.box(0, 11, w, 2).fill(p.theme.ink);
                int tint = offline ? Theme.BAD : denied ? p.theme.quiet : guest ? Theme.WHITE : p.theme.b;
                int used = p.text(label, inset, 3, w - 2 * inset, tint);
                int room = p.width(count);
                if (room > 0 && w - used >= room + 12) p.text(count, w - room - inset, 3, room, p.theme.soft);
                p.part(1);
                if (offline) for (int at = 0; at < w; at += 8) p.box(at, 13, Math.min(5, w - at), 1).fill(tint);
                else if (guest || denied) p.box(0, 13, w, 1).fill(tint);
                else p.line(0, 13, w, 1);
            }));
        }
        if (!options.isEmpty()) {
            int size = Math.min(4, options.size()), first = Math.clamp(index - 1, 0, options.size() - size);
            var labels = new String[size];
            int needed = 0;
            for (int i = 0; i < size; i++) {
                var match = options.get(i + first);
                labels[i] = (match.replacement() + "  " + match.label()).stripTrailing();
                needed = Math.max(needed, ui.type().width(labels[i], false));
            }
            int w = Math.min(needed + 18, ui.wide() - 12);
            var rows = new Node[size];
            for (int i = 0; i < size; i++) {
                String label = labels[i];
                boolean selected = i + first == index;
                rows[i] = Node.stack().size(w, 16).key(label).paint(p -> p.text(label, 8, 4, w - 16, selected ? Theme.WHITE : p.theme.soft));
            }
            int h = size * 16 + 6;
            root.with(Node.stack(new Parts(ui).list(index - first, rows).at(3, 3)).size(w + 6, h)
                .at(Math.clamp(caret * ui.wide() / width, 3, ui.wide() - w - 9), y - h - (channel ? 16 : 3))
                .key("choices").paint(p -> p.box(0, 0, w + 6, h).cut(3).fill(p.theme.ink).ring(p.theme.trim, p.theme.trim)));
        }
        return root;
    }

    static String count(Model.Snapshot data, int available, java.util.function.ToIntFunction<String> width) {
        if (data.access() != null && data.access().guest()) {
            int size = data.people().size(), here = 0;
            boolean told = false;
            for (var person : data.people().values()) {
                boolean on = false;
                for (var account : person.accounts()) {
                    told |= account.online() != null;
                    on |= Boolean.TRUE.equals(account.online());
                }
                if (on) here++;
            }
            String people = told ? here + " online" : size + (size == 1 ? " person" : " people");
            return width.applyAsInt(people) <= available ? people : "";
        }
        int players = 0, guests = 0;
        for (var person : data.people().values()) {
            for (var account : person.accounts()) {
                if (account.world() == null) continue;
                players++;
                if (person.guest()) guests++;
                break;
            }
        }
        String online = players + " online";
        if (width.applyAsInt(online) > available) return "";
        if (guests == 0) return online;
        String all = online + " · " + guests + (guests == 1 ? " guest" : " guests");
        return width.applyAsInt(all) <= available ? all : online;
    }
}
