package odyssey.home;

import static odyssey.ui.Color.alpha;

import java.util.Map;
import java.util.function.Consumer;
import odyssey.net.Model;
import odyssey.net.Model.Person;
import odyssey.net.Wire;
import odyssey.shop.Faces;
import odyssey.shop.Worn;
import odyssey.ui.Icon;
import odyssey.ui.Node;
import odyssey.ui.Parts;
import odyssey.ui.Quads;
import odyssey.ui.Theme;
import odyssey.ui.Ui;

public final class PictureView implements Ui.View {
    public enum State { LOADING, READY, FAILED }

    public interface Source {
        State state();

        int[] size();

        void open();

        int frame();

        int[] corner(int frame);

        void save(Consumer<Boolean> saved);

        void again();

        void close();

        String link();
    }

    public record Place(int left, int top, int wide, int tall) {
        public static Place of(int w, int h, int across, int down, int dot) {
            int roomX = Math.max(1, (across - 2 * MARGIN - 2) * dot), roomY = Math.max(1, (down - 2 * MARGIN - 2 - FOOT) * dot), step = Math.min(roomX / w, roomY / h);
            double scale = step > 0 ? step : Math.min(roomX / (double) w, roomY / (double) h);
            int wide = Math.max(1, (int) Math.round(w * scale)), tall = Math.max(1, (int) Math.round(h * scale));
            return new Place((across * dot - wide) / 2, (down * dot - tall - FOOT * dot) / 2, wide, tall);
        }
    }

    public static final int MARGIN = 16, GAP = 8, FOOT = GAP + 19;
    private static final int KEYS = 55, FACE = 24, ENOUGH = 160, BIGGEST = 4096;
    private final Source source;
    private final Faces faces;
    private final String from, author, account;
    private State seen;
    private int version = -1;
    private boolean saved, copied, lost;
    private int frame;
    private Place place = new Place(0, 0, 1, 1);

    public PictureView(Source source, Faces faces, String from, String author, String account) {
        this.source = source;
        this.faces = faces;
        this.from = from;
        this.author = author;
        this.account = account;
    }

    public static int[] expected(Wire.File file) {
        boolean known = file.width() != null && file.height() != null && file.width() > 0 && file.height() > 0;
        return known ? new int[] {Math.min(file.width(), BIGGEST), Math.min(file.height(), BIGGEST)} : new int[] {320, 180};
    }

    public Place place() { return place; }

    @Override
    public String title() { return "Picture"; }

    @Override
    public boolean stale() { return seen != source.state() || frame != source.frame() || version != faces.version(); }

    @Override
    public boolean escape() {
        source.close();
        return true;
    }

    @Override
    public Node build(Ui ui) {
        seen = source.state();
        frame = source.frame();
        version = faces.version();
        faces.paint();
        Theme t = ui.theme();
        Parts parts = new Parts(ui);
        int across = ui.wide(), down = ui.high(), dot = ui.dot();
        int[] size = source.size(), corner = source.corner(frame);
        place = Place.of(size[0], size[1], across, down, dot);
        int left = place.left() / dot, top = place.top() / dot, wide = Math.ceilDiv(place.left() + place.wide(), dot) - left, tall = Math.ceilDiv(place.top() + place.tall(), dot) - top;
        Person sender = from == null ? null : Model.current().people().get(from);
        String name = sender == null ? author == null ? "" : author : sender.name(), head = account != null ? account : sender == null ? null : People.main(sender);
        Worn worn = Worn.of(sender == null ? Map.of() : sender.look());
        Node root = Node.stack().size(across, down).says("Close", "Picture", name, "").act(source::close).paint(p -> p.box(0, 0, across, down).fill(alpha(t.night, .88)));
        int inX = place.left() - left * dot, inY = place.top() - top * dot;
        root.with(Node.stack().at(left, top).size(wide, tall).key("picture").says("Picture", "Picture", name, "").paint(p -> {
            p.box(-1, -1, wide + 2, tall + 2).fill(t.night).ring(t.line);
            if (seen != State.READY) return;
            var picture = p.picture(Quads.PICTURE, corner[0], corner[1], size[0], size[1], inX, inY, place.wide(), place.tall(), Theme.WHITE);
            if (place.wide() < size[0]) picture.smooth();
        }));
        if (seen != State.READY) {
            Node wait = seen == State.LOADING ? Node.text("Loading", t.quiet) : Node.column(Node.text("Couldn't load", t.soft), parts.button("Try again", null, Parts.Kind.PLAIN, source::again)).gap(6).center();
            root.with(Node.column(Node.space(), wait, Node.space()).center().size(across, Math.max(tall, 40)).at(0, top + Math.min(0, (tall - 40) / 2)));
        }
        return below(root, parts, ui, worn, name, head, left - 1, wide + 2, top + tall + 1 + GAP);
    }

    private Node below(Node root, Parts parts, Ui ui, Worn wears, String sender, String head, int left, int wide, int y) {
        String name = lost ? "Couldn't save" : sender;
        Worn worn = lost ? Worn.NOTHING : wears;
        int offset = head != null && faces.slot(head) >= 0 ? FACE : 0;
        int named = name.isEmpty() ? 0 : offset + ui.type().width(name, false) - 1, both = named + (named > 0 ? GAP : 0) + KEYS, room = ui.wide() - 2 * MARGIN;
        boolean apart = wide >= Math.min(both, ENOUGH);
        int span = apart ? wide : Math.min(both, room), start = apart ? left : (ui.wide() - span) / 2;
        if (named > 0) root.with(Node.stack().size(Math.min(named, span - KEYS - GAP), 16).at(start, y).key("sender").paint(p -> {
            if (offset > 0) worn.head(p, faces, head, 0, 0, 16, 1);
            worn.name(p, name, offset, 5, span - KEYS - GAP - offset + 1, 1, lost ? Theme.DANGER : Theme.TEXT, 1);
        }));
        Node save = parts.key(saved ? Icon.TICK : Icon.SAVE, "Save", false, () -> source.save(done -> {
            saved = done;
            lost = !done;
            ui.invalidate();
        }));
        if (seen != State.READY) save.lock("Not loaded yet");
        Node link = parts.key(copied ? Icon.TICK : Icon.LINK, "Copy link", false, () -> {
            ui.copy(source.link());
            copied = true;
        });
        return root.with(parts.bar(link, save, parts.key(Icon.OPEN, "Open in browser", false, source::open)).key("keys").at(start + span - KEYS, y - 2));
    }
}
