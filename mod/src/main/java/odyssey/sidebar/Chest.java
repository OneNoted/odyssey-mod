package odyssey.sidebar;

import java.util.List;

public interface Chest {
    int EMPTY = -2;

    Box container();

    List<Box> taken();

    int version();

    int slots();

    int x(int slot);

    int y(int slot);

    int item(int slot);

    String text(int slot);

    int carried(int id);

    void open(int id, boolean uses);

    void copy(String text);

    record Bare(Box container) implements Chest {
        @Override
        public List<Box> taken() { return List.of(); }

        @Override
        public int version() { return 0; }

        @Override
        public int slots() { return 0; }

        @Override
        public int x(int slot) { return 0; }

        @Override
        public int y(int slot) { return 0; }

        @Override
        public int item(int slot) { return EMPTY; }

        @Override
        public String text(int slot) { return ""; }

        @Override
        public int carried(int id) { return 0; }

        @Override
        public void open(int id, boolean uses) {}

        @Override
        public void copy(String text) {}
    }
}
