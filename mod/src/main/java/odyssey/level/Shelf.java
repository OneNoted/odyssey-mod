package odyssey.level;

import java.nio.ByteBuffer;
import odyssey.ui.Paint;

public final class Shelf {
    public static final int LOOK = Show.LOOK;

    private Shelf() {}

    public static void look(ByteBuffer out, Paint.Body body, int main, int accent) {
        out.clear().putFloat(0).putFloat(0).putFloat(1).putFloat(1);
        out.putFloat(body.tier()).putFloat(body.left()).putFloat(0).putFloat(0);
        out.putFloat(body.side()).putFloat(body.side()).putFloat(0).putFloat(Peaks.FOOT - Peaks.HIGH[body.tier()] / 2f);
        Show.color(Show.color(out, main), accent).flip();
    }

    public static void now(ByteBuffer out, Paint.Body body, float t) {
        out.clear().putFloat(4 + t).putFloat(0).putFloat(0).putFloat(Peaks.scale(body.tier(), 2 * body.radius()));
        out.putFloat(0).putFloat(0).putFloat(0).putFloat(0).flip();
    }
}
