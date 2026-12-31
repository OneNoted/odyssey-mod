package odyssey.game;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.imageio.ImageIO;

public final class Strangers {
    public static final List<UUID> ASKED = new CopyOnWriteArrayList<>();

    private Strangers() {}

    public static volatile boolean silent, stalled;
    public static final List<Long> LOOKUPS = new CopyOnWriteArrayList<>(), DOWNLOADS = new CopyOnWriteArrayList<>(), HUNG = new CopyOnWriteArrayList<>();
    public static final java.util.concurrent.atomic.AtomicInteger BUSY = new java.util.concurrent.atomic.AtomicInteger();
    public static volatile int most;
    public static volatile boolean crossed;

    public static InputStream open(String name) {
        DOWNLOADS.add(System.nanoTime());
        most = Math.max(most, BUSY.incrementAndGet());
        InputStream skin = stalled ? new Hanging() : skin(name);
        return new java.io.FilterInputStream(skin) {
            private final java.util.concurrent.atomic.AtomicBoolean closed = new java.util.concurrent.atomic.AtomicBoolean();

            @Override
            public void close() throws IOException {
                if (closed.compareAndSet(false, true)) BUSY.decrementAndGet();
                super.close();
            }
        };
    }

    private static final class Hanging extends InputStream {
        private final java.util.concurrent.CountDownLatch gate = new java.util.concurrent.CountDownLatch(1);
        private final long from = System.nanoTime();

        @Override
        public int read() throws IOException {
            try {
                gate.await();
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
            throw new IOException("closed");
        }

        @Override
        public void close() {
            if (gate.getCount() > 0) HUNG.add(System.nanoTime() - from);
            gate.countDown();
        }
    }

    public static GameProfile profile(UUID account) {
        if (!Thread.currentThread().getName().equals("faces")) return null;
        ASKED.add(account);
        LOOKUPS.add(System.nanoTime());
        crossed |= BUSY.get() > 0;
        if (silent) return null;
        String skin = account.toString().replace("-", "").repeat(2);
        Property textures = new Property("textures", Base64.getEncoder().encodeToString(("{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + skin + "\"}}}").getBytes(StandardCharsets.UTF_8)));
        return new GameProfile(account, "Invented", new PropertyMap(ImmutableMultimap.of("textures", textures)));
    }

    public static InputStream skin(String name) {
        Random dice = new Random(name.hashCode());
        int skin = 0xFF000000 | 150 + dice.nextInt(90) << 16 | 110 + dice.nextInt(70) << 8 | 80 + dice.nextInt(60), hair = 0xFF000000 | dice.nextInt(0x707070), eye = 0xFF000000 | dice.nextInt(0xA0C0FF);
        BufferedImage out = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 64; i++) {
            int x = i % 8, y = i / 8;
            out.setRGB(8 + x, 8 + y, y < 2 || y < 5 && (x == 0 || x == 7) ? hair : y == 4 && (x == 1 || x == 6) ? 0xFFFFFFFF : y == 4 && (x == 2 || x == 5) ? eye : skin);
        }
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        try {
            ImageIO.write(out, "png", png);
        } catch (IOException full) {
            throw new UncheckedIOException(full);
        }
        return new ByteArrayInputStream(png.toByteArray());
    }

    public static int known() {
        try {
            var slots = Heads.class.getDeclaredField("slots");
            slots.setAccessible(true);
            return ((java.util.Map<?, ?>) slots.get(Heads.ALL)).size();
        } catch (ReflectiveOperationException changed) {
            throw new AssertionError(changed);
        }
    }
}
