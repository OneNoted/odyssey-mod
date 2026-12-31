package odyssey.platform;

import odyssey.sidebar.Fit;
import org.joml.Matrix3x2fStack;
import org.joml.Vector2i;
import org.joml.Vector2ic;

public final class Tight {
    private static Matrix3x2fStack pose;

    private Tight() {}

    static Runnable around(Matrix3x2fStack on, Runnable draw) {
        return () -> {
            on.pushMatrix();
            pose = on;
            try {
                draw.run();
            } finally {
                pose = null;
                on.popMatrix();
            }
        };
    }

    public static Vector2ic place(int wide, int high, int x, int y, int w, int h) {
        if (pose == null) return null;
        Fit fit = Fit.of(wide, high, x, y, w, h);
        pose.scale(fit.scale());
        return new Vector2i(fit.x(), fit.y());
    }
}
