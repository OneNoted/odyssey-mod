package odyssey.lookup;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import odyssey.lookup.Catalogue.*;

final class Cache {
    private static final int VERSION = 0x4c480002, FIRST = 0x4c480001;
    private static final Kind[] KINDS = Kind.values();
    private static final Tier[] TIERS = Tier.values();

    static void write(Map<Feed, List<Entry>> lists, OutputStream stream) throws IOException {
        var out = new DataOutputStream(stream);
        out.writeInt(VERSION);
        out.writeByte(lists.size());
        for (var part : lists.entrySet()) {
            var bytes = new ByteArrayOutputStream();
            try (var w = new Writer(new GZIPOutputStream(bytes))) {
                w.list(part.getValue(), w::entry);
            }
            out.writeByte(part.getKey().ordinal());
            out.writeInt(bytes.size());
            bytes.writeTo(out);
        }
    }

    static Map<Feed, List<Entry>> read(InputStream stream) throws IOException { return read(stream, java.util.EnumSet.allOf(Feed.class)); }

    static Map<Feed, List<Entry>> read(InputStream stream, java.util.Set<Feed> wanted) throws IOException {
        var in = new DataInputStream(stream);
        int version = in.readInt();
        if (version != VERSION && version != FIRST) throw new IOException("Unknown catalogue version");
        var lists = new EnumMap<Feed, List<Entry>>(Feed.class);
        for (int n = in.readUnsignedByte(); n > 0; n--) {
            int id = in.read();
            if (id == -1) break;
            int length;
            try {
                length = in.readInt();
            } catch (java.io.EOFException truncated) {
                break;
            }
            if (length < 0 || length > 16_000_000) break;
            byte[] data = in.readNBytes(length);
            if (data.length != length) break;
            if (id >= Feed.values().length || !wanted.contains(Feed.values()[id])) continue;
            try (var gzip = new GZIPInputStream(new ByteArrayInputStream(data))) {
                var r = new Reader(gzip, version == FIRST);
                var entries = r.list(r::entry);
                if (r.read() == -1) lists.put(Feed.values()[id], entries);
            } catch (IOException | RuntimeException broken) {
                continue;
            }
        }
        return lists;
    }

    private static final class Writer extends DataOutputStream {
        private final Map<String, Integer> ids = new HashMap<>();
        Writer(OutputStream out) { super(out); }

        interface Put<T> { void put(T value) throws IOException; }
        <T> void list(List<T> values, Put<T> put) throws IOException {
            if (values.size() > 65535) throw new IOException("List too long");
            writeShort(values.size());
            for (T value : values) put.put(value);
        }

        void text(String s) throws IOException {
            int size = ids.size();
            int id = ids.computeIfAbsent(s, k -> size);
            writeShort(id);
            if (id == size) {
                if (size > 65535) throw new IOException("Too many strings");
                writeUTF(s);
            }
        }

        void stat(Stat s) throws IOException {
            text(s.name()); writeInt(s.min()); writeInt(s.max()); writeBoolean(s.percent()); writeBoolean(s.good());
        }

        void source(Source s) throws IOException {
            text(s.name()); text(s.type()); writeInt(s.x()); writeInt(s.y()); writeInt(s.z()); writeByte(s.placed() ? 1 + Math.min(254, s.reach()) : 0);
        }

        void entry(Entry e) throws IOException {
            text(e.name()); writeByte(e.kind().ordinal()); writeByte(e.tier().ordinal()); text(e.sub()); writeInt(e.level());
            Icon i = e.icon();
            text(i.item()); writeInt(i.model()); text(i.select()); text(i.skin());
            Details d = e.details();
            list(d.needs(), this::text); list(d.base(), this::stat); list(d.stats(), this::stat);
            list(d.sources(), this::source); list(d.notes(), this::text); list(d.majors(), this::text);
            text(d.set()); text(d.lore()); text(e.key()); writeInt(e.maximum()); text(e.emblem()); text(e.api());
        }
    }

    private static final class Reader extends DataInputStream {
        private final List<String> strings = new ArrayList<>();
        private final boolean first;

        Reader(GZIPInputStream in, boolean first) throws IOException {
            super(new ByteArrayInputStream(in.readNBytes(32_000_000)));
            this.first = first;
        }

        interface Get<T> { T get() throws IOException; }
        <T> List<T> list(Get<T> get) throws IOException {
            int n = readUnsignedShort();
            if (n == 0) return List.of();
            var values = new ArrayList<T>(n);
            for (int i = 0; i < n; i++) values.add(get.get());
            return List.copyOf(values);
        }

        String text() throws IOException {
            int id = readUnsignedShort();
            if (id == strings.size()) strings.add(readUTF());
            return strings.get(id);
        }

        Stat stat() throws IOException { return new Stat(text(), readInt(), readInt(), readBoolean(), readBoolean()); }
        Source source() throws IOException {
            String name = text(), type = text();
            int x = readInt(), y = readInt(), z = readInt(), reach = readUnsignedByte() - 1;
            return new Source(name, type, x, y, z, reach >= 0, Math.max(0, reach));
        }

        Entry entry() throws IOException {
            String name = text();
            var kind = KINDS[readUnsignedByte()];
            var tier = TIERS[readUnsignedByte()];
            String sub = text();
            int level = readInt();
            var icon = new Icon(text(), readInt(), text(), text());
            var details = new Details(list(this::text), list(this::stat), list(this::stat), list(this::source), list(this::text), list(this::text), text(), text());
            String key = text();
            int maximum = readInt();
            return new Entry(name, kind, tier, sub, level, icon, details, key, maximum, first ? "" : text(), first ? name : text());
        }
    }
}
