package odyssey.ui;

public interface Grip {
    void take(float now);

    void pull(double x, double y, float now);

    void leave(float now);

    void zoom(double lines, double x, double y, float now);
}
