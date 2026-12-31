package odyssey.lookup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import odyssey.lookup.Catalogue.Kind;
import odyssey.ui.Edit;

public final class Results {
    public static final Set<Kind> ITEMS = EnumSet.complementOf(EnumSet.of(Kind.PLACE, Kind.TERRITORY, Kind.EVENT)), ALL = EnumSet.allOf(Kind.class);
    private static final int KEPT = 20;
    private static final List<String> PAST = new ArrayList<>();
    private static String last = "";
    private int[] room = {};
    private Search asked;
    private String read = "";
    private List<Edit.Span> known = List.of();

    public static String last() { return last; }
    public static void typed(String query) { last = query; }

    public static void keep() {
        String query = last.strip();
        if (query.isEmpty()) return;
        PAST.remove(query);
        PAST.addFirst(query);
        if (PAST.size() > KEPT) PAST.removeLast();
    }

    public static List<String> past() { return List.copyOf(PAST); }

    public List<Edit.Span> known(Library.Snapshot data, String text) {
        if (data == null || data.search() == null) return List.of();
        if (asked == data.search() && read.equals(text)) return known;
        asked = data.search();
        read = text;
        int[] at = asked.known(text);
        List<Edit.Span> out = new ArrayList<>();
        for (int i = 0; i < at.length; i += 2) out.add(new Edit.Span(at[i], at[i + 1]));
        return known = out;
    }

    public int[] of(Library.Snapshot data, String query, Set<Kind> kinds) {
        Catalogue all = data.catalogue();
        if (all == null) return new int[0];
        if (query.isBlank()) return data.search().browse(kinds);
        if (room.length != all.size()) room = new int[all.size()];
        int hits = data.search().run(query, room), kept = 0;
        int[] out = new int[hits];
        for (int i = 0; i < hits; i++) if (kinds.contains(all.kind(room[i]))) out[kept++] = room[i];
        return Arrays.copyOf(out, kept);
    }
}
