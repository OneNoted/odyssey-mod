package odyssey.preview;

import java.util.ArrayList;
import java.util.List;
import odyssey.lookup.Library;
import odyssey.lookup.Names;
import odyssey.sidebar.Box;
import odyssey.sidebar.Chest;

public final class Room implements Chest {
    public final List<Integer> opened = new ArrayList<>();
    public final List<Box> taken = new ArrayList<>();
    public final String[] names;
    public Box container;
    public int version;
    public String copied = "";
    public int each = 3;

    public Room(int wide, int high, String... names) {
        container = new Box((wide - 176) / 2, (high - 166) / 2, 176, 166);
        this.names = names;
    }

    @Override
    public Box container() { return container; }

    @Override
    public List<Box> taken() { return taken; }

    @Override
    public void copy(String text) { copied = text; }

    @Override
    public int version() { return version; }

    @Override
    public int slots() { return names.length; }

    @Override
    public int x(int slot) { return container.x() + 8 + slot % 9 * 18; }

    @Override
    public int y(int slot) { return container.y() + 18 + slot / 9 * 18; }

    @Override
    public int item(int slot) { return names[slot].isEmpty() ? EMPTY : Library.find(names[slot]); }

    @Override
    public String text(int slot) { return names[slot]; }

    @Override
    public int carried(int id) {
        int count = 0;
        for (String name : names) if (Library.find(name) == id && id != Names.UNKNOWN) count += each;
        return count;
    }

    @Override
    public void open(int id, boolean uses) { opened.add(uses ? -id : id); }
}
