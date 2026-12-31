package odyssey.map;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import odyssey.settings.Shared;

public final class Terrain {
    public record Picture(String name, int x, int z, int wide, int tall, String md5, int bytes) {}
    public record Answer(InputStream body, boolean continues) {}
    public interface Web { Answer open(Picture picture, long from) throws IOException; }

    public static final Source.Grid GRID = new Source.Grid(-2560, -6656, 18, 26, 5);
    // https://github.com/Wynntils/Static-Storage/blob/8845235674b130b099f336b2c28bd423e05bfe2e/Reference/maps.json
    private static final String COMMIT = "8845235674b130b099f336b2c28bd423e05bfe2e", FROM = "https://raw.githubusercontent.com/Wynntils/Static-Storage/" + COMMIT + "/Reference/maps/map-";
    public static final List<Picture> PICTURES = List.of(
        new Picture("main-1-1", -2560, -6144, 1536, 1024, "7a95ae2adc362a2de2ab87c9e0b42fe3", 447063),
        new Picture("main-1-2", -1024, -6144, 2048, 1024, "eeb9d40d384a9b9c484c68812e64dae7", 685591),
        new Picture("main-1-3", 1024, -6144, 1024, 1024, "e4916b87ff5a876121cb18e4fe71f833", 195435),
        new Picture("main-2-1", -2560, -5120, 1536, 1024, "4f82fdf7d236847a364fd4dcb255ca0f", 586522),
        new Picture("main-2-2", -1024, -5120, 2048, 1024, "b87e757f54aca695e7c4a34a61bea779", 1154398),
        new Picture("main-2-3", 1024, -5120, 1024, 1024, "3587c0e3efda0416e508dedffca2d86e", 337640),
        new Picture("main-3-1", -2560, -4096, 1536, 1024, "b6510a279b68d110794c5664a1448639", 304981),
        new Picture("main-3-2", -1024, -4096, 2048, 1024, "11518a2131a7a79b4f91df099001dc86", 310813),
        new Picture("main-3-3", 1024, -4096, 1024, 1024, "839c11d838362ed3196de2df55f00a88", 171155),
        new Picture("main-4-1", -2560, -3072, 1536, 1024, "65f0a737954308ae51d897ea9a945a90", 463473),
        new Picture("main-4-2", -1024, -3072, 2048, 1024, "79ca79cdb1d645e8f498fd192cc21d02", 407566),
        new Picture("main-4-3", 1024, -3072, 1024, 1024, "271e8cb474932e7f282562577c4fd5e7", 189469),
        new Picture("main-5-1", -2560, -2048, 1536, 1024, "be3a656cc94d9ef1c08c707b7ae19f4e", 666164),
        new Picture("main-5-2", -1024, -2048, 2048, 1024, "0dad1891954e86a122ac34f06d768ce6", 1133933),
        new Picture("main-5-3", 1024, -2048, 1024, 1024, "fb59c8dd7d5f27b436455b42763d6cb0", 261210),
        new Picture("main-6-1", -2560, -1024, 1536, 1024, "8f3b79b3694f746bb084f785e7ab2469", 523955),
        new Picture("main-6-2", -1024, -1024, 2048, 1024, "1a84cd7be0595a9d4a386755c07e66ba", 888300),
        new Picture("main-6-3", 1024, -1024, 1024, 1024, "87989e0ebb017cbc337a7ca1bfe9c63d", 195494),
        new Picture("realm-of-light", -1536, -6656, 1024, 1024, "357a5b04fa1d2ad9c804b3a6e1e71391", 65785)
    );
    private static final int MAGIC = 0x4C414E53, FORMAT = 1, MARKS = 16, HEAD = 4096, SIDE = Source.SIDE, PIXELS = SIDE * SIDE, COLORS = 256, PIECE = PIXELS + COLORS * 4;
    private static final long SOON = 60_000, LATE = 30 * 60_000, OTHER = 2000;
    private static volatile Terrain only;
    private static final AtomicBoolean STARTED = new AtomicBoolean();
    private final List<Picture> pictures;
    private final Path folder;
    private final Shared shared;
    private final FileChannel file;
    private final long[] base = new long[GRID.levels()];
    private final AtomicIntegerArray versions = new AtomicIntegerArray(GRID.tiles());
    private final boolean[] here;
    private volatile int arrived;

    Terrain(Path folder, List<Picture> pictures) throws IOException {
        this.folder = folder;
        this.pictures = pictures;
        here = new boolean[pictures.size()];
        long at = HEAD;
        for (int level = 0; level < base.length; level++) {
            base[level] = at;
            at += (long) GRID.columns(level) * GRID.rows(level) * (level == 0 ? PIECE : Source.BYTES);
        }
        Files.createDirectories(folder);
        shared = new Shared(folder.resolve("land.lock"));
        file = FileChannel.open(folder.resolve(name()), StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE, StandardOpenOption.SPARSE);
        long size = at;
        shared.alone(() -> {
            ByteBuffer head = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
            if (file.size() != size || file.read(head, 0) < 8 || head.getInt(0) != MAGIC || head.getInt(4) != FORMAT) {
                file.truncate(0);
                file.write(ByteBuffer.allocate(1), size - 1);
                file.write(head.clear().putInt(MAGIC).putInt(FORMAT).flip(), 0);
            }
            notice();
        });
    }

    private static String name() { return "land-" + COMMIT.substring(0, 8) + ".bin"; }
    public static Terrain now() { return only; }

    static synchronized Terrain open(Path folder, boolean create) {
        if (only != null || !create && !Files.exists(folder.resolve(name()))) return only;
        try {
            return only = new Terrain(folder, PICTURES);
        } catch (IOException | RuntimeException broken) {
            Worker.problems.accept("The map's pictures are not available: " + broken);
            return null;
        }
    }

    public static synchronized void preview(Path pictures) {
        Terrain land = open(pictures.resolveSibling("built"), true);
        try {
            if (!land.whole()) land.gather(pictures, (picture, from) -> { throw new IOException("Not here: " + picture.name); }, () -> true);
        } catch (IOException missing) {
            throw new java.io.UncheckedIOException(missing);
        }
    }

    public static void start(Path folder, Path theirs, String agent, BooleanSupplier wanted, Consumer<String> problems) {
        begin(() -> {
            for (long pause = SOON; wanted.getAsBoolean(); pause = Math.min(pause * 2, LATE)) try {
                Terrain land = open(folder, true);
                if (land == null) throw new IOException("there is no place to keep them");
                while (!land.gather(theirs, (picture, from) -> fetch(picture, from, agent), wanted)) Thread.sleep(OTHER);
                land.tidy();
                return true;
            } catch (IOException | RuntimeException cut) {
                if (!wanted.getAsBoolean()) return false;
                problems.accept("The map's pictures are not complete yet, trying again in " + pause / 60_000 + " min: " + cut);
                Thread.sleep(pause);
            }
            return false;
        });
    }

    static boolean begin(Callable<Boolean> work) {
        if (STARTED.getAndSet(true)) return false;
        Thread thread = Thread.ofPlatform().daemon().name("land").unstarted(() -> {
            boolean finished = false;
            try {
                finished = work.call();
            } catch (Exception stopped) {
                Worker.problems.accept("The map's pictures stopped loading: " + stopped);
            } finally {
                STARTED.set(finished);
            }
        });
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
        return true;
    }

    private static Answer fetch(Picture picture, long from, String agent) throws IOException {
        var connection = (HttpURLConnection) URI.create(FROM + picture.name + ".png").toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(15000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent", agent);
        if (from > 0) connection.setRequestProperty("Range", "bytes=" + from + "-");
        int code = connection.getResponseCode();
        if (code == 200 || code == 206 && from > 0) return new Answer(connection.getInputStream(), code == 206);
        connection.disconnect();
        throw new IOException("map-" + picture.name + " returned " + code);
    }

    public boolean whole() { return arrived == pictures.size(); }
    boolean has(int tile) { return versions.get(tile) != 0; }
    int version(int tile) { return versions.get(tile); }

    boolean gather(Path theirs, Web web, BooleanSupplier wanted) throws IOException {
        for (int i = 0; i < pictures.size(); i++) {
            int index = i;
            notice();
            if (here[index]) continue;
            Picture picture = pictures.get(index);
            byte[] found = known(picture, theirs);
            if (found == null) found = load(index, web, wanted);
            if (found == null) continue;
            int[] pixels = Png.read(found, picture.wide, picture.tall);
            shared.alone(() -> {
                notice();
                if (here[index]) return;
                put(picture, pixels);
                file.write(ByteBuffer.wrap(new byte[] {1}), MARKS + index);
                notice();
            });
        }
        return whole();
    }

    private void notice() throws IOException {
        ByteBuffer marks = ByteBuffer.allocate(here.length);
        file.read(marks, MARKS);
        for (int i = 0; i < here.length; i++) {
            if (here[i] || marks.get(i) == 0) continue;
            here[i] = true;
            Picture picture = pictures.get(i);
            for (int level = 0; level < GRID.levels(); level++) for (int row = row(picture.z, level); row <= row(picture.z + picture.tall - 1, level); row++)
                for (int column = column(picture.x, level); column <= column(picture.x + picture.wide - 1, level); column++) versions.incrementAndGet(GRID.tile(level, column, row));
            arrived++;
        }
    }

    void tidy() throws IOException {
        try (DirectoryStream<Path> old = Files.newDirectoryStream(folder, "{land-*.bin,*.part}")) {
            for (Path one : old) if (!one.getFileName().toString().equals(name()) && !one.toFile().delete()) Worker.problems.accept("Still in use, so it stays for now: " + one.getFileName());
        }
    }

    private static int column(int x, int level) { return x - GRID.left() >> 8 + level; }
    private static int row(int z, int level) { return z - GRID.top() >> 8 + level; }

    private static byte[] known(Picture picture, Path theirs) throws IOException {
        Path other = theirs.resolve(picture.md5 + ".png");
        if (!Files.isRegularFile(other) || Files.size(other) != picture.bytes) return null;
        byte[] bytes = Files.readAllBytes(other);
        return right(bytes, picture) ? bytes : null;
    }

    private byte[] load(int index, Web web, BooleanSupplier wanted) throws IOException {
        Picture picture = pictures.get(index);
        try (FileChannel part = FileChannel.open(folder.resolve(picture.md5 + ".part"), StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE); FileLock mine = claim(part)) {
            if (mine == null) return null;
            notice();
            if (here[index]) return null;
            if (part.size() > picture.bytes) part.truncate(0);
            if (part.size() < picture.bytes) {
                Answer answer = web.open(picture, part.size());
                try (InputStream in = answer.body) {
                    if (!answer.continues) part.truncate(0);
                    part.position(part.size());
                    byte[] some = new byte[1 << 16];
                    for (int read = in.read(some); read >= 0 && part.position() < picture.bytes; read = in.read(some)) {
                        if (!wanted.getAsBoolean()) throw new IOException("The map's land was turned off");
                        part.write(ByteBuffer.wrap(some, 0, (int) Math.min(read, picture.bytes - part.position())));
                    }
                }
                if (part.size() < picture.bytes) throw new EOFException("map-" + picture.name + " was cut off");
            }
            ByteBuffer bytes = ByteBuffer.allocate(picture.bytes);
            while (bytes.hasRemaining()) if (part.read(bytes, bytes.position()) < 0) throw new EOFException("map-" + picture.name + " was cut off");
            if (right(bytes.array(), picture)) return bytes.array();
            part.truncate(0);
            throw new IOException("map-" + picture.name + " is not the picture we know");
        }
    }

    private static FileLock claim(FileChannel part) throws IOException {
        try {
            return part.tryLock();
        } catch (OverlappingFileLockException taken) {
            return null;
        }
    }

    private static boolean right(byte[] bytes, Picture picture) {
        try {
            return bytes.length == picture.bytes && HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(bytes)).equals(picture.md5);
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }

    private void put(Picture picture, int[] pixels) throws IOException {
        boolean above = picture.z < PICTURES.getFirst().z;
        ByteBuffer out = ByteBuffer.allocateDirect(Source.BYTES);
        int[] tile = new int[PIXELS];
        for (int row = row(picture.z, 0); row <= row(picture.z + picture.tall - 1, 0); row++) for (int column = column(picture.x, 0); column <= column(picture.x + picture.wide - 1, 0); column++) {
            read(0, column, row, out);
            out.clear().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(tile);
            int left = GRID.left() + column * SIDE - picture.x, top = GRID.top() + row * SIDE - picture.z;
            for (int i = 0; i < PIXELS; i++) {
                int pixel = pixels[(top + (i >> 8)) * picture.wide + left + (i & 255)];
                if (pixel != 0 && (above || tile[i] == 0)) tile[i] = pixel;
            }
            piece(column, row, tile);
        }
        for (int level = 1; level < GRID.levels(); level++) for (int row = row(picture.z, level); row <= row(picture.z + picture.tall - 1, level); row++)
            for (int column = column(picture.x, level); column <= column(picture.x + picture.wide - 1, level); column++) halve(level, column, row, out);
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
        write(out.clear(), base[0] + (long) (row * GRID.columns() + column) * PIECE);
    }

    private static int nearest(ByteBuffer colors, int color) {
        int best = 1, least = Integer.MAX_VALUE;
        for (int i = 1; i < COLORS; i++) {
            int other = colors.getInt(PIXELS + i * 4), away = 0;
            for (int shift = 0; shift < 24; shift += 8) away += ((other >> shift & 255) - (color >> shift & 255)) * ((other >> shift & 255) - (color >> shift & 255));
            if (away < least) {
                least = away;
                best = i;
            }
        }
        return best;
    }

    private void halve(int level, int column, int row, ByteBuffer below) throws IOException {
        ByteBuffer out = ByteBuffer.allocateDirect(Source.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        int[] four = new int[4];
        for (int quarter = 0; quarter < 4; quarter++) {
            int x = column * 2 + (quarter & 1), z = row * 2 + (quarter >> 1), half = SIDE / 2;
            if (x >= GRID.columns(level - 1) || z >= GRID.rows(level - 1)) continue;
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
        write(out.clear(), base[level] + (long) (row * GRID.columns(level) + column) * Source.BYTES);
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
        int size = level == 0 ? PIECE : Source.BYTES;
        long at = base[level] + (long) (row * GRID.columns(level) + column) * size;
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
