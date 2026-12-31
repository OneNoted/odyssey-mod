package odyssey.level;

import java.nio.ByteBuffer;
import odyssey.ui.Paint;

public final class Shelf {
    public static final int LOOK = 7 * 16;

    private Shelf() {}

    public static void look(ByteBuffer out, Paint.Body body, int main, int accent) {
        out.clear().putFloat(0).putFloat(0).putFloat(1).putFloat(1);
        for (int i = 0; i < 4; i++) out.putFloat(0);
        out.putFloat(0).putFloat(0).putFloat(body.tier()).putFloat(body.left());
        Show.color(Show.color(Show.color(out, main, 0), accent, 0), 0, 0);
        out.putFloat(body.side()).putFloat(body.side()).putFloat(0).putFloat(0).flip();
    }

    public static void now(ByteBuffer out, Paint.Body body, float t) {
        out.clear().putFloat(4 + t).putFloat(0).putFloat(0).putFloat(body.radius());
        out.putFloat(0).putFloat(0).putFloat(1).putFloat(0).flip();
    }
}
