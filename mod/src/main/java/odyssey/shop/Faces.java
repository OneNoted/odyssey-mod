package odyssey.shop;

public interface Faces {
    int PIXELS = 8, COLUMNS = 16, MOST = COLUMNS * COLUMNS;

    Faces NONE = new Faces() {
        @Override
        public int slot(String account) { return -1; }

        @Override
        public int version() { return 0; }
    };

    int slot(String account);

    int version();

    default void paint() {}
}
