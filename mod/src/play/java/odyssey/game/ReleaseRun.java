package odyssey.game;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.util.Base64;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import odyssey.Brand;
import odyssey.net.Update;
import odyssey.platform.Client;
import odyssey.play.mixin.ChatClick;
import odyssey.settings.Settings;

@SuppressWarnings("UnstableApiUsage")
public final class ReleaseRun {
    public static volatile int port, clicks;
    public static volatile Component last;
    private static final String BASE = "https://github.com/example/test/releases/";

    private ReleaseRun() {}

    private static String hash(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private static java.lang.reflect.Field field(String name) throws ReflectiveOperationException {
        var field = Updates.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void click(Style style) {
        if (!((ChatClick) Client.shown()).play$click(style, false) || clicks != 0) throw new AssertionError("Click reached the server");
    }

    private static Style offer(ClientGameTestContext game, Update.Release release) throws Exception {
        field("offer").set(null, release);
        game.runOnClient(mc -> Updates.tick());
        if (!last.getString().contains(release.version()) || !last.getString().contains("[Install on quit]"))
            throw new AssertionError("No versioned offer");
        return last.getSiblings().getLast().getStyle();
    }

    private static Thread run(Update updater) {
        return Thread.startVirtualThread(() -> {
            try { Updates.run(updater); }
            catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
            catch (Exception failed) { throw new AssertionError(failed); }
        });
    }

    public static void play(ClientGameTestContext game, Consumer<String> shot) {
        String mode = Settings.UPDATES.get();
        HttpServer server = null;
        Thread worker = null;
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            var keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
            var requests = new AtomicInteger();
            var downloads = new AtomicInteger();
            String minecraft = Brand.BUILT_FOR;
            byte[] metadata = """
                {"id":"%s","version":"9.8.7","environment":"client","depends":{"java":"*","minecraft":"*","fabricloader":"*","fabric-api":"*"}}
                """.formatted(Brand.ID).getBytes(StandardCharsets.UTF_8);
            var bytes = new ByteArrayOutputStream();
            try (var zip = new ZipOutputStream(bytes)) {
                zip.putNextEntry(new ZipEntry("fabric.mod.json"));
                zip.write(metadata);
            }
            byte[] jar = bytes.toByteArray();
            byte[] manifest = """
                format=1
                url=%sdownload/v9.8.7/%s-%s.jar
                version=9.8.7
                size=%d
                sha256=%s
                metadataSha256=%s
                requires.minecraft=*
                requires.fabricloader=*
                requires.fabric-api=*
                requires.java=*
                """.formatted(BASE, Brand.ID, minecraft, jar.length, hash(jar), hash(metadata)).getBytes(StandardCharsets.UTF_8);
            var signer = Signature.getInstance("Ed25519");
            signer.initSign(keys.getPrivate());
            signer.update(manifest);
            byte[] signature = signer.sign();
            server.createContext("/example/test/releases/", exchange -> {
                try (exchange) {
                    var path = exchange.getRequestURI().getPath();
                    byte[] data = path.endsWith(".manifest.sig") ? signature : path.endsWith(".manifest") ? manifest : jar;
                    requests.incrementAndGet();
                    if (data == jar) downloads.incrementAndGet();
                    exchange.sendResponseHeaders(200, data.length);
                    exchange.getResponseBody().write(data);
                }
            });
            server.start();
            port = server.getAddress().getPort();
            var target = Files.writeString(Files.createDirectories(java.nio.file.Path.of("test-release")).resolve("fiction.jar"), "old");
            String key = Base64.getEncoder().encodeToString(keys.getPublic().getEncoded());
            var updater = new Update(target, minecraft, BASE, key, (id, value) -> true);
            var policy = (Update.Switch) field("updates").get(null);
            game.runOnClient(mc -> {
                Settings.UPDATES.set("Off");
                policy.start(false);
                if (!(Client.shown() instanceof ChatScreen)) Client.show(new ChatScreen("", false));
            });
            worker = run(updater);
            Thread.sleep(1150);
            if (!worker.isAlive() || requests.get() != 0) throw new AssertionError("Off contacted the server");
            game.runOnClient(mc -> Settings.UPDATES.set("Ask first"));
            var stale = offer(game, new Update.Release("9.8.6", java.net.URI.create(BASE), 1, "", "", java.util.Map.of()));
            field("offer").set(null, null);
            policy.start(true);
            game.waitFor(mc -> {
                Updates.tick();
                return last.getString().contains("9.8.7 is available.");
            }, 200);
            var current = last.getSiblings().getLast().getStyle();
            shot.accept("update-offer");
            game.runOnClient(mc -> click(stale));
            Thread.sleep(650);
            if (policy.allowed("Ask first", "9.8.6") || policy.allowed("Ask first", "9.8.7") || requests.get() != 2 || downloads.get() != 0)
                throw new AssertionError("Premature installation");
            game.runOnClient(mc -> click(current));
            worker.join(6000);
            game.runOnClient(mc -> Updates.tick());
            if (worker.isAlive() || downloads.get() != 1 || !last.getString().contains("9.8.7 installs when you quit."))
                throw new AssertionError("No confirmation");
            shot.accept("update-confirmed");
            System.out.println("[play] good: Off made no requests, stale and current buttons, one signed download after consent, confirmation and zero custom packets");

            field("install").set(null, null);
            field("offer").set(null, null);
            policy.accept(null);
            var folder = target.resolveSibling("." + Brand.ID + "-updates");
            String previous = hash("previous release".getBytes(StandardCharsets.UTF_8));
            Files.writeString(folder.resolve("receipt"), previous);
            Files.writeString(folder.resolve("installer.bin"), "previous installer");
            Files.writeString(folder.resolve(previous + ".part"), "interrupted");
            String latest = hash(jar);
            var stage = folder.resolve(latest + ".part");
            Files.write(stage, new byte[jar.length]);
            var restart = new Update(target, minecraft, BASE, key, (id, value) -> true);
            if (restart.notice(Brand.VERSION) != null) throw new AssertionError("Claimed a failed installation");
            game.runOnClient(mc -> Settings.UPDATES.set("When I quit"));
            worker = run(restart);
            worker.join(6000);
            if (worker.isAlive() || requests.get() != 6 || downloads.get() != 2 || field("install").get(null) == null
                || !Files.readString(folder.resolve("receipt")).equals(previous)
                || Files.mismatch(target, folder.resolve("installer.bin")) != -1
                || !java.util.Arrays.equals(Files.readAllBytes(stage), jar))
                throw new AssertionError("A previous attempt blocked the latest release");
            System.out.println("[play] good: fresh check and download after an interrupted install, no click");
        } catch (Exception failed) { throw new AssertionError(failed); }
        finally {
            if (worker != null) worker.interrupt();
            if (server != null) server.stop(0);
            port = 0;
            try { field("install").set(null, null); field("offer").set(null, null); }
            catch (Exception failed) { throw new AssertionError(failed); }
            game.runOnClient(mc -> Settings.UPDATES.set(mode));
        }
    }
}
