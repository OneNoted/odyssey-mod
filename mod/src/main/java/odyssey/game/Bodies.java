package odyssey.game;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import odyssey.level.Shelf;
import odyssey.level.Show;
import odyssey.platform.SkyGpu;
import odyssey.ui.Paint;
import odyssey.ui.Ui;

final class Bodies {
    private static final int BEATS = 11;
    private static final ByteBuffer LOOK = ByteBuffer.allocateDirect(Shelf.LOOK).order(ByteOrder.nativeOrder()), NOW = ByteBuffer.allocateDirect(Show.NOW).order(ByteOrder.nativeOrder());
    private static List<Paint.Body> drawn = List.of();
    private static int beat;

    private Bodies() {}

    static void draw(Ui ui) {
        List<Paint.Body> bodies = ui.bodies();
        int now = ui.still() ? 0 : (int) (ui.now() * BEATS);
        if (bodies.isEmpty() || !Sky.warm() || bodies == drawn && now == beat) return;
        for (int i = 0; i < bodies.size(); i++) {
            Paint.Body body = bodies.get(i);
            if ((i > 0 || now == beat) && i < drawn.size() && body.equals(drawn.get(i))) continue;
            Shelf.look(LOOK, body, ui.theme().main, ui.theme().accent);
            Shelf.now(NOW, body, i > 0 ? 0 : now / (float) BEATS);
            SkyGpu.write(true, true, LOOK);
            SkyGpu.write(true, false, NOW);
            SkyGpu.shelve();
        }
        drawn = bodies;
        beat = now;
    }

    static void close() {
        drawn = List.of();
        SkyGpu.closeShelf();
    }
}
