package odyssey.chat;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.BiConsumer;

public final class Redactions<T> {
    private record Part<T>(WeakReference<T> text, boolean quote) {}
    private final LinkedHashMap<String, List<Part<T>>> shown = new LinkedHashMap<>();
    private final LinkedHashSet<String> gone = new LinkedHashSet<>();
    private final BiConsumer<T, Boolean> replace;

    public Redactions(BiConsumer<T, Boolean> replace) { this.replace = replace; }

    public void watch(String id, T text, boolean quote) {
        if (gone.contains(id)) { replace.accept(text, quote); return; }
        var parts = shown.computeIfAbsent(id, key -> new ArrayList<>());
        parts.removeIf(part -> part.text.refersTo(null));
        parts.add(new Part<>(new WeakReference<>(text), quote));
        if (shown.size() > 4096) shown.pollFirstEntry();
    }

    public void remove(String id) {
        gone.add(id);
        if (gone.size() > 4096) gone.removeFirst();
        var parts = shown.remove(id);
        if (parts == null) return;
        for (var part : parts) {
            var text = part.text.get();
            if (text != null) replace.accept(text, part.quote);
        }
    }

    public boolean missing(String id) { return gone.contains(id); }
    public void clear() { shown.clear(); gone.clear(); }
}
