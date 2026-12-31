package odyssey.map;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.zip.InflaterInputStream;

final class Png {
    private static final long START = 0x89504E470D0A1A0AL;

    private Png() {}

    static int[] read(byte[] file, int wide, int tall) throws IOException {
        try {
            ByteBuffer in = ByteBuffer.wrap(file);
            if (in.getLong() != START) throw new IOException("Not a PNG");
            int[] colors = new int[256];
            List<InputStream> data = new ArrayList<>();
            for (String kind = ""; !kind.equals("IEND"); ) {
                int length = in.getInt();
                byte[] name = new byte[4];
                in.get(name);
                kind = new String(name, StandardCharsets.US_ASCII);
                int at = in.position();
                switch (kind) {
                    case "IHDR" -> {
                        if (in.getInt(at) != wide || in.getInt(at + 4) != tall || in.getInt(at + 8) != 0x08030000 || in.get(at + 12) != 0) throw new IOException("Not the kind of PNG we know");
                    }
                    case "PLTE" -> { for (int i = 0; i < length / 3; i++) colors[i] = 0xFF000000 | (file[at + i * 3 + 2] & 255) << 16 | (file[at + i * 3 + 1] & 255) << 8 | file[at + i * 3] & 255; }
                    case "tRNS" -> { for (int i = 0; i < length; i++) colors[i] = file[at + i] == 0 ? 0 : colors[i] & 0xFFFFFF | (file[at + i] & 255) << 24; }
                    case "IDAT" -> data.add(new ByteArrayInputStream(file, at, length));
                    default -> {}
                }
                in.position(at + length + 4);
            }
            return pixels(new InflaterInputStream(new SequenceInputStream(Collections.enumeration(data))), colors, wide, tall);
        } catch (java.nio.BufferUnderflowException | IndexOutOfBoundsException | IllegalArgumentException broken) {
            throw new IOException("A broken PNG", broken);
        }
    }

    private static int[] pixels(InputStream in, int[] colors, int wide, int tall) throws IOException {
        int[] out = new int[wide * tall];
        byte[] row = new byte[wide], above = new byte[wide];
        for (int z = 0; z < tall; z++) {
            int filter = in.read();
            if (in.readNBytes(row, 0, wide) < wide) throw new IOException("The PNG is cut off");
            for (int x = 0; x < wide; x++) {
                int a = x == 0 ? 0 : row[x - 1] & 255, b = above[x] & 255, c = x == 0 ? 0 : above[x - 1] & 255;
                row[x] += (byte) switch (filter) {
                    case 0 -> 0;
                    case 1 -> a;
                    case 2 -> b;
                    case 3 -> a + b >> 1;
                    case 4 -> Math.abs(b - c) <= Math.abs(a - c) && Math.abs(b - c) <= Math.abs(a + b - 2 * c) ? a : Math.abs(a - c) <= Math.abs(a + b - 2 * c) ? b : c;
                    default -> throw new IOException("Unknown PNG filter " + filter);
                };
                out[z * wide + x] = colors[row[x] & 255];
            }
            byte[] swap = above;
            above = row;
            row = swap;
        }
        return out;
    }
}
