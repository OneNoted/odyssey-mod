package odyssey.map;

import static java.nio.file.StandardOpenOption.READ;
import static java.nio.file.StandardOpenOption.WRITE;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javax.imageio.ImageIO;

public final class Terrain {
    record Picture(String name, int x, int z, int wide, int tall, String md5) {}
    interface Web { InputStream open(Picture picture) throws IOException; }

    static final int SIDE = 256, BYTES = SIDE * SIDE * 4, LEFT = -2560, TOP = -6656, LEVELS = 5;
    // https://github.com/Wynntils/Static-Storage/blob/8845235674b130b099f336b2c28bd423e05bfe2e/Reference/maps.json
    private static final String COMMIT = "8845235674b130b099f336b2c28bd423e05bfe2e", NAME = "land-" + COMMIT.substring(0, 8) + ".bin";
    private static final String FROM = "https://raw.githubusercontent.com/Wynntils/Static-Storage/" + COMMIT + "/Reference/maps/map-";
    private static final String MIRROR = "https://cdn.jsdelivr.net/gh/Wynntils/Static-Storage@" + COMMIT + "/Reference/maps/map-";
    private static final String[] MAIN = {
        "7a95ae2adc362a2de2ab87c9e0b42fe3", "eeb9d40d384a9b9c484c68812e64dae7", "e4916b87ff5a876121cb18e4fe71f833",
        "4f82fdf7d236847a364fd4dcb255ca0f", "b87e757f54aca695e7c4a34a61bea779", "3587c0e3efda0416e508dedffca2d86e",
        "b6510a279b68d110794c5664a1448639", "11518a2131a7a79b4f91df099001dc86", "839c11d838362ed3196de2df55f00a88",
        "65f0a737954308ae51d897ea9a945a90", "79ca79cdb1d645e8f498fd192cc21d02", "271e8cb474932e7f282562577c4fd5e7",
        "be3a656cc94d9ef1c08c707b7ae19f4e", "0dad1891954e86a122ac34f06d768ce6", "fb59c8dd7d5f27b436455b42763d6cb0",
        "8f3b79b3694f746bb084f785e7ab2469", "1a84cd7be0595a9d4a386755c07e66ba", "87989e0ebb017cbc337a7ca1bfe9c63d"
    };
    static final List<Picture> PICTURES = pictures();
    private static final int MAGIC = 0x4C414E53, FORMAT = 1, MARKS = 16, HEAD = 4096, MOST = 4 << 20;
    private static final int PIXELS = SIDE * SIDE, COLORS = 256, PIECE = PIXELS + COLORS * 4, ALL = tiles(1);
    private static final long SIZE = HEAD + (long) ALL * PIECE + (long) (tiles(LEVELS) - ALL) * BYTES, SOON = 60_000, LATE = 30 * 60_000;
    private static final AtomicBoolean STARTED = new AtomicBoolean();
    private static volatile Terrain only;
    private static volatile String state = "";
    private final FileChannel file;

    private Terrain(FileChannel file) { this.file = file; }

    static int columns(int level) { return 18 + (1 << level) - 1 >> level; }
    static int rows(int level) { return 26 + (1 << level) - 1 >> level; }
    static int tiles(int levels) { return levels == 0 ? 0 : tiles(levels - 1) + columns(levels - 1) * rows(levels - 1); }
    static int tile(int level, int column, int row) { return tiles(level) + row * columns(level) + column; }

    private static List<Picture> pictures() {
        int[] left = {-2560, -1024, 1024, 2048};
        List<Picture> out = new ArrayList<>();
        for (int i = 0; i < MAIN.length; i++) {
            int column = i % 3, row = i / 3;
            out.add(new Picture("main-" + (row + 1) + "-" + (column + 1), left[column], -6144 + row * 1024, left[column + 1] - left[column], 1024, MAIN[i]));
        }
        out.add(new Picture("realm-of-light", -1536, -6656, 1024, 1024, "357a5b04fa1d2ad9c804b3a6e1e71391"));
        return List.copyOf(out);
    }

    public static Terrain now() { return only; }
    public static String state() { return only == null ? state : ""; }

    public static synchronized Terrain open(Path folder) {
        Path path = folder.resolve(NAME);
        if (only == null && Files.exists(path)) try {
            FileChannel file = FileChannel.open(path, READ);
            ByteBuffer head = ByteBuffer.allocate(MARKS + PICTURES.size()).order(ByteOrder.LITTLE_ENDIAN);
            file.read(head, 0);
            boolean whole = file.size() == SIZE && head.getInt(0) == MAGIC && head.getInt(4) == FORMAT;
            for (int i = MARKS; i < head.capacity(); i++) whole &= head.get(i) == 1;
            if (whole) only = new Terrain(file);
            else file.close();
        } catch (IOException broken) {
            Worker.problems.accept("The map's pictures are not available: " + broken);
        }
        return only;
    }

    public static void start(Path folder, Path theirs, String agent, BooleanSupplier wanted, Consumer<String> problems) {
        if (STARTED.getAndSet(true)) return;
        Thread.ofPlatform().daemon().name("land").priority(Thread.MIN_PRIORITY).start(() -> {
            int round = 0;
            for (long pause = SOON; wanted.getAsBoolean(); pause = Math.min(pause * 2, LATE)) try {
                boolean second = round++ % 2 == 1;
                if (open(folder) == null) {
                    state = "Loading the land…";
                    build(folder, PICTURES, theirs, picture -> either(picture, agent, second), wanted);
                }
                if (open(folder) != null) return;
            } catch (IOException | RuntimeException cut) {
                if (!wanted.getAsBoolean()) break;
                state = "Couldn't load the land";
                problems.accept("The map's pictures are not complete yet, trying again in " + pause / 60_000 + " min: " + cut);
                LockSupport.parkNanos(pause * 1_000_000);
            }
            state = "";
            STARTED.set(false);
        });
    }

    private static InputStream either(Picture picture, String agent, boolean second) throws IOException {
        try { return fetch(picture, agent, second ? MIRROR : FROM); }
        catch (IOException blocked) { return fetch(picture, agent, second ? FROM : MIRROR); }
    }

    private static InputStream fetch(Picture picture, String agent, String from) throws IOException {
        var connection = (HttpURLConnection) URI.create(from + picture.name + ".png").toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(15000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent", agent);
        if (connection.getResponseCode() != 200) throw new IOException("map-" + picture.name + " returned " + connection.getResponseCode());
        return connection.getInputStream();
    }

    static Terrain build(Path folder, List<Picture> pictures, Path theirs, Web web, BooleanSupplier wanted) throws IOException {
        Files.createDirectories(folder);
        for (Picture picture : pictures) {
            if (!wanted.getAsBoolean()) throw new IOException("The map's land was turned off");
            if (kept(folder, picture) == null && kept(theirs, picture) == null) load(folder, picture, web);
        }
        Path part = Files.createTempFile(folder, "land", ".new");
        try (FileChannel file = FileChannel.open(part, READ, WRITE)) {
            Terrain land = new Terrain(file);
            land.write(ByteBuffer.allocate(1), SIZE - 1);
            for (Picture picture : pictures) {
                byte[] ours = kept(folder, picture);
                land.put(picture, ImageIO.read(new ByteArrayInputStream(ours != null ? ours : kept(theirs, picture))));
            }
            for (int level = 1; level < LEVELS; level++) for (int row = 0; row < rows(level); row++) {
                for (int column = 0; column < columns(level); column++) land.halve(level, column, row);
            }
            byte[] marks = new byte[PICTURES.size()];
            Arrays.fill(marks, (byte) 1);
            land.write(ByteBuffer.allocate(MARKS + marks.length).order(ByteOrder.LITTLE_ENDIAN).putInt(0, MAGIC).putInt(4, FORMAT).put(MARKS, marks), 0);
        }
        Files.move(part, folder.resolve(NAME), StandardCopyOption.REPLACE_EXISTING);
        try (DirectoryStream<Path> old = Files.newDirectoryStream(folder, "{land*,*.png,*.part}")) {
            for (Path one : old) if (!one.endsWith(NAME)) Files.deleteIfExists(one);
        }
        return new Terrain(FileChannel.open(folder.resolve(NAME), READ));
    }

    private static byte[] kept(Path folder, Picture picture) throws IOException {
        Path file = folder.resolve(picture.md5 + ".png");
        byte[] bytes = Files.isRegularFile(file) ? Files.readAllBytes(file) : new byte[0];
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(bytes)).equals(picture.md5) ? bytes : null;
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }

    private static void load(Path folder, Picture picture, Web web) throws IOException {
        try (InputStream in = web.open(picture)) {
            Files.write(folder.resolve(picture.md5 + ".png"), in.readNBytes(MOST));
        }
        if (kept(folder, picture) == null) throw new IOException("map-" + picture.name + " is not the picture we know");
    }

    private static long place(int level, int column, int row) {
        if (level == 0) return HEAD + (long) (row * columns(0) + column) * PIECE;
        return HEAD + (long) ALL * PIECE + (long) (tile(level, column, row) - ALL) * BYTES;
    }

    private void put(Picture picture, BufferedImage image) throws IOException {
        int left = picture.x - LEFT >> 8, top = picture.z - TOP >> 8;
        ByteBuffer out = ByteBuffer.allocateDirect(BYTES);
        int[] tile = new int[PIXELS], pixels = new int[PIXELS];
        for (int row = 0; row < picture.tall >> 8; row++) for (int column = 0; column < picture.wide >> 8; column++) {
            read(0, left + column, top + row, out);
            out.clear().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(tile);
            image.getRGB(column * SIDE, row * SIDE, SIDE, SIDE, pixels, 0, SIDE);
            for (int i = 0; i < PIXELS; i++) if (pixels[i] >>> 24 != 0) tile[i] = pixels[i] & 0xFF00FF00 | (pixels[i] & 255) << 16 | pixels[i] >> 16 & 255;
            piece(left + column, top + row, tile);
        }
    }

    private void piece(int column, int row, int[] tile) throws IOException {
        ByteBuffer out = ByteBuffer.allocateDirect(PIECE).order(ByteOrder.LITTLE_ENDIAN);
        Map<Integer, Integer> known = new HashMap<>();
        known.put(0, 0);
        for (int i = 0; i < PIXELS; i++) {
            Integer index = known.get(tile[i]);
            if (index == null) {
                index = known.size() < COLORS ? known.size() : nearest(out, tile[i]);
                if (known.size() < COLORS) out.putInt(PIXELS + index * 4, tile[i]);
                known.put(tile[i], index);
            }
            out.put(i, (byte) (int) index);
        }
        write(out.clear(), place(0, column, row));
    }

    private static int nearest(ByteBuffer colors, int color) {
        int best = 1, least = Integer.MAX_VALUE;
        for (int i = 1; i < COLORS; i++) {
            int other = colors.getInt(PIXELS + i * 4), away = 0;
            for (int shift = 0; shift < 24; shift += 8) {
                int apart = (other >> shift & 255) - (color >> shift & 255);
                away += apart * apart;
            }
            if (away < least) {
                least = away;
                best = i;
            }
        }
        return best;
    }

    private void halve(int level, int column, int row) throws IOException {
        ByteBuffer out = ByteBuffer.allocate(BYTES).order(ByteOrder.LITTLE_ENDIAN), below = ByteBuffer.allocate(BYTES);
        int[] four = new int[4];
        for (int quarter = 0; quarter < 4; quarter++) {
            int x = column * 2 + (quarter & 1), z = row * 2 + (quarter >> 1), half = SIDE / 2;
            if (x >= columns(level - 1) || z >= rows(level - 1)) continue;
            read(level - 1, x, z, below);
            below.order(ByteOrder.LITTLE_ENDIAN);
            for (int j = 0; j < half; j++) for (int i = 0; i < half; i++) {
                int from = (j * 2 * SIDE + i * 2) * 4;
                four[0] = below.getInt(from);
                four[1] = below.getInt(from + 4);
                four[2] = below.getInt(from + SIDE * 4);
                four[3] = below.getInt(from + SIDE * 4 + 4);
                out.putInt((((quarter >> 1) * half + j) * SIDE + (quarter & 1) * half + i) * 4, mean(four));
            }
        }
        write(out.clear(), place(level, column, row));
    }

    static int mean(int[] four) {
        int alpha = 0;
        for (int one : four) alpha += one >>> 24;
        if (alpha == 0) return 0;
        int out = (alpha + 2) / 4 << 24;
        for (int shift = 0; shift < 24; shift += 8) {
            long sum = 0;
            for (int one : four) sum += (long) (one >>> 24) * (one >> shift & 255) * (one >> shift & 255);
            out |= (int) Math.round(Math.sqrt((double) sum / alpha)) << shift;
        }
        return out;
    }

    private void write(ByteBuffer data, long at) throws IOException { while (data.hasRemaining()) at += file.write(data, at); }

    void read(int level, int column, int row, ByteBuffer out) throws IOException {
        long at = place(level, column, row);
        ByteBuffer in = level == 0 ? ByteBuffer.allocate(PIECE).order(ByteOrder.LITTLE_ENDIAN) : out.clear();
        while (in.hasRemaining()) if (file.read(in, at + in.position()) < 0) throw new EOFException("The map's land is cut off");
        if (level > 0) return;
        out.clear().order(ByteOrder.LITTLE_ENDIAN);
        int[] colors = new int[COLORS];
        in.position(PIXELS).asIntBuffer().get(colors);
        byte[] pixels = in.array();
        for (int i = 0; i < PIXELS; i++) out.putInt(i * 4, colors[pixels[i] & 255]);
    }
}
