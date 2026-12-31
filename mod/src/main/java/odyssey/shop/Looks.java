package odyssey.shop;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import odyssey.net.Lists;
import odyssey.ui.Theme;

public final class Looks {
    public record Look(String id, String kind, String text, Integer price, boolean owned, int left, int right, String words, long revision) {
        public boolean onSale() { return !owned && price != null && equals(find(id)); }
    }

    private static final int INK = 0xFF0D162C;
    private static final Set<String> FRAMES = Set.of("ring");
    private static volatile Looks now;
    private final Map<String, Look> all = new HashMap<>();
    public final List<Look> shelf;

    public Looks(Lists.Shop shop) {
        List<Look> kept = new ArrayList<>();
        for (Lists.Look item : shop.items()) {
            Look look = read(item);
            if (look == null) continue;
            all.put(look.id, look);
            if (look.price != null || look.owned) kept.add(look);
        }
        shelf = List.copyOf(kept);
    }

    public static Looks now() { return now; }
    public static boolean empty() { return now == null || now.shelf.isEmpty(); }
    public static void show(Lists.Shop shop) { now = new Looks(shop); }
    public static void forget() { now = null; }

    static Look find(String id) {
        Looks looks = now;
        return looks == null || id == null ? null : looks.all.get(id);
    }

    private static Look read(Lists.Look item) {
        Lists.Style style = item.style();
        if (style == null || item.id() == null || item.kind() == null) return null;
        List<Integer> colors = style.colors();
        boolean known = switch (item.kind()) {
            case "name", "accent" -> colors != null && !colors.isEmpty();
            case "frame" -> style.art() != null && FRAMES.contains(style.art());
            case "title" -> style.text() != null && !style.text().isBlank();
            default -> false;
        };
        if (!known) return null;
        int left = colors == null || colors.isEmpty() ? 0 : readable(colors.getFirst()), right = colors == null || colors.isEmpty() ? 0 : readable(colors.getLast());
        return new Look(item.id(), item.kind(), item.text() == null ? "" : item.text(), item.price(), item.owned(), left, right, style.text() == null ? "" : style.text(), item.revision());
    }

    private static int readable(int color) { return Theme.readable(color | 0xFF000000, INK); }
}
