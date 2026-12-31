package odyssey.chat;

import java.lang.ref.WeakReference;
import java.util.Arrays;

public final class NameShades {
    private static final class Entry extends WeakReference<Object> {
        final Lines.Shade shade;
        Entry next;

        Entry(Object ink, Lines.Shade shade, Entry next) {
            super(ink);
            this.shade = shade;
            this.next = next;
        }
    }

    private final Entry[] entries = new Entry[2048];
    private int sweep;

    private int bucket(Object ink) { return System.identityHashCode(ink) & (entries.length - 1); }

    public void put(Object ink, Lines.Shade shade) {
        Entry previous = null;
        for (Entry entry = entries[sweep]; entry != null; entry = entry.next) {
            if (!entry.refersTo(null)) previous = entry;
            else if (previous == null) entries[sweep] = entry.next;
            else previous.next = entry.next;
        }
        sweep = (sweep + 1) % entries.length;
        int index = bucket(ink);
        entries[index] = new Entry(ink, shade, entries[index]);
    }

    public Lines.Shade get(Object ink) {
        for (Entry entry = entries[bucket(ink)]; entry != null; entry = entry.next)
            if (entry.refersTo(ink)) return entry.shade;
        return null;
    }

    public void clear() { Arrays.fill(entries, null); }
}
