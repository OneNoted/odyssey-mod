package odyssey.preview;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;
import odyssey.ui.Tray;

final class Shapes implements Tray {
    static final int ACROSS = 24;
    private final Map<Object, Integer> places = new HashMap<>();
    private final int cell;

    Shapes(int cell) { this.cell = cell; }

    @Override
    public int find(Object icon) {
        int place = places.computeIfAbsent(icon, key -> places.size());
        return place % ACROSS * cell | place / ACROSS * cell << 16;
    }

    @Override
    public int size() { return cell; }

    ByteBuffer pixels() {
        int side = ACROSS * cell, dot = cell / 16;
        ByteBuffer out = ByteBuffer.allocateDirect(side * side * 4).order(ByteOrder.nativeOrder());
        places.forEach((icon, place) -> {
            int hash = icon.hashCode() * 0x9E3779B1;
            for (int y = 2 * dot; y < 14 * dot; y++) for (int x = 2 * dot; x < 14 * dot; x++) {
                boolean rim = x < 3 * dot || y < 3 * dot || x >= 13 * dot || y >= 13 * dot;
                float tone = rim ? .16f : y >= 10 * dot ? .85f : .62f;
                int at = ((place / ACROSS * cell + y) * side + place % ACROSS * cell + x) * 4;
                for (int c = 0; c < 3; c++) out.put(at + c, (byte) (255 * tone * (.55f + (hash >>> 8 * c + 8 & 255) / 560f)));
                out.put(at + 3, (byte) 255);
            }
        });
        return out;
    }
}
