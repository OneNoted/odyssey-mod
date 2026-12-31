package odyssey.level;

import java.nio.ByteBuffer;

final class Shard {
    static final int PIECES = 20, SIZE = 41, HALF = 10;
    static final float FLIGHT = .46f, DONE = .30f + (PIECES - 1) * .050f + FLIGHT;
    private static final double[][] CORNERS = {{0, -.98}, {-.45, -.30}, {.45, -.30}, {-.07, -.13}, {0, .98}};
    private static final int[][] FACES = {{0, 1, 3}, {0, 3, 2}, {1, 3, 4}, {2, 3, 4}};
    private static final byte[] CELLS = new byte[SIZE * SIZE];
    private static final float[] STARTS = new float[PIECES], MIDDLES = new float[PIECES * 2];

    static {
        int[] sizes = new int[PIECES];
        for (int i = 0; i < SIZE * SIZE; i++) {
            double x = (i % SIZE + .5) / SIZE * 2 - 1, y = (i / SIZE + .5) / SIZE * 2 - 1;
            int face = face(x, y);
            if (face < 0) continue;
            int piece = nearest(x, y);
            CELLS[i] = (byte) (piece + 1 | face << 5);
            MIDDLES[piece * 2] += i % SIZE;
            MIDDLES[piece * 2 + 1] += i / SIZE;
            sizes[piece]++;
        }
        for (int i = 0; i < PIECES; i++) {
            MIDDLES[i * 2] /= sizes[i];
            MIDDLES[i * 2 + 1] /= sizes[i];
            int turn = 0;
            for (int j = 0; j < PIECES; j++) if (chance(j, 31) < chance(i, 31)) turn++;
            STARTS[i] = .30f + turn * .050f;
        }
    }

    private Shard() {}

    static float chance(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFFFFFFL) / 4294967296f;
    }

    private static int face(double x, double y) {
        for (int f = 0; f < FACES.length; f++) {
            boolean in = false;
            for (int i = 0; i < 3; i++) {
                double[] a = CORNERS[FACES[f][i]], b = CORNERS[FACES[f][(i + 2) % 3]];
                if (a[1] > y != b[1] > y && x < (b[0] - a[0]) * (y - a[1]) / (b[1] - a[1]) + a[0]) in = !in;
            }
            if (in) return f;
        }
        return -1;
    }

    private static int nearest(double x, double y) {
        int best = 0;
        double least = 9;
        for (int i = 0; i < PIECES; i++) {
            double down = -.86 + 1.72 * (i + .5) / PIECES, wide = down < -.30 ? (down + .98) / .68 * .45 : (.98 - down) / 1.28 * .45;
            double away = Math.hypot(x - ((i % 2 == 0 ? -.5 : .5) * wide + (chance(i, 21) - .5) * wide * .6), (y - down) * 1.3);
            if (away >= least) continue;
            least = away;
            best = i;
        }
        return best;
    }

    static int landed(float t) {
        int count = 0;
        for (float start : STARTS) if (t >= start + FLIGHT) count++;
        return count;
    }

    static float heat(float t) {
        if (t >= DONE) return Math.min(1, .60f + .40f * (float) Math.exp(-(t - DONE) * 4));
        float beat = 0;
        for (float start : STARTS) if (t >= start + FLIGHT) beat = Math.max(beat, (float) Math.exp(-(t - start - FLIGHT) * 12));
        return .45f * landed(t) / PIECES + .12f * beat;
    }

    static void describe(ByteBuffer out) {
        for (int i = 0; i < PIECES; i++) {
            double from = -Math.PI / 2 + (chance(i, 32) - .5) * 4.4;
            float spin = (chance(i, 34) < .5f ? -1 : 1) * (4 + 5 * chance(i, 35));
            out.putFloat(STARTS[i]).putFloat((float) Math.cos(from) * (120 + 70 * chance(i, 33))).putFloat((float) Math.sin(from) * 58 - 14).putFloat(spin);
        }
        for (int i = 0; i < PIECES; i++) out.putFloat(MIDDLES[i * 2]).putFloat(MIDDLES[i * 2 + 1]).putFloat(chance(i, 41)).putFloat(chance(i, 42));
        for (int i = 0; i < SIZE * SIZE; i += 4) {
            int word = 0;
            for (int j = 0; j < 4 && i + j < SIZE * SIZE; j++) word |= (CELLS[i + j] & 255) << j * 8;
            out.putInt(word);
        }
    }
}
