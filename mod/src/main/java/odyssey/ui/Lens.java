package odyssey.ui;

public abstract class Lens {
    protected float zoom = 1, left, top;

    protected abstract void aim(float now, boolean still, int dot);
}
