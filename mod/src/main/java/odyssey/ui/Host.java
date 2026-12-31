package odyssey.ui;

public interface Host {
    Type type();

    String clipboard();

    void clipboard(String text);

    void close();

    default Tray tray() { return null; }

    default void tick() {}

    default boolean living() { return true; }

    default void writing(boolean on, int x, int y, int w, int h) {}
}
