package odyssey.net;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import odyssey.Brand;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(45)
class InstallTest {
    private static final String ROOT = "https://github.com/example/project/releases/";
    private final List<ProcessHandle> helpers = new java.util.ArrayList<>();
    private KeyPair keys;
    private HttpServer server;
    private Path target, folder;
    private String key, first, second;

    @BeforeEach void setup(@TempDir Path home) throws Exception {
        Path mods = Files.createDirectories(home.resolve("Game A & B; #1 (Å)").resolve("mods"));
        target = mods.resolve("Client #1.jar");
        folder = Files.createDirectory(mods.resolve("." + Brand.ID + "-updates"));
        keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        key = Base64.getEncoder().encodeToString(keys.getPublic().getEncoded());
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        Files.write(target, jar("{\"version\":\"1.0.0\"}".getBytes(StandardCharsets.UTF_8)));
        first = offer("2.9.0");
        second = offer("2.10.0");
        server.start();
    }

    @AfterEach void stop() throws Exception {
        if (server != null) server.stop(0);
        for (var helper : helpers) helper.onExit().get(10, TimeUnit.SECONDS);
    }

    private static byte[] jar(byte[] metadata) throws Exception {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes); var code = Install.class.getResourceAsStream("Install.class")) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write(metadata);
            zip.putNextEntry(new ZipEntry("odyssey/net/Install.class"));
            code.transferTo(zip);
        }
        return bytes.toByteArray();
    }

    private void serve(String path, byte[] bytes) {
        server.createContext("/" + path, exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
    }

    private String offer(String version) throws Exception {
        byte[] raw = """
            {"id":"%s","version":"%s","environment":"client","depends":{"java":">=25","minecraft":"~26.4","fabricloader":"*","fabric-api":"*"}}
            """.formatted(Brand.ID, version).getBytes(StandardCharsets.UTF_8);
        byte[] jar = jar(raw);
        String hash = Install.digest(jar);
        byte[] manifest = """
            format=1
            url=%sdownload/v%s/%s-26.4.1.jar
            version=%s
            size=%d
            sha256=%s
            metadataSha256=%s
            requires.minecraft=~26.4
            requires.fabricloader=*
            requires.fabric-api=*
            requires.java=>=25
            """.formatted(ROOT, version, Brand.ID, version, jar.length, hash, Install.digest(raw)).getBytes(StandardCharsets.UTF_8);
        var signer = Signature.getInstance("Ed25519");
        signer.initSign(keys.getPrivate());
        signer.update(manifest);
        serve(version, manifest);
        serve(version + ".sig", signer.sign());
        serve(version + ".jar", jar);
        return hash;
    }

    public static final class Player {
        private static byte[] fetch(String url) throws IOException {
            try (var in = URI.create(url).toURL().openStream()) { return in.readAllBytes(); }
        }

        public static void main(String[] args) throws Exception {
            Path jar = Path.of(args[0]);
            var update = new Update(jar, "26.4.1", ROOT, args[1], (id, value) -> true);
            try (var lease = update.playing(); var open = new ZipFile(jar.toFile())) {
                String original = Install.hash(jar);
                var input = new java.io.BufferedReader(new java.io.InputStreamReader(System.in, StandardCharsets.UTF_8));
                Update.Prepared install = null;
                byte[] raw = open.getInputStream(open.getEntry("fabric.mod.json")).readAllBytes();
                String running = com.google.gson.JsonParser.parseString(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject().get("version").getAsString();
                System.out.println(java.util.Objects.requireNonNullElse(update.notice(running), "ready"));
                for (String line; (line = input.readLine()) != null;) {
                    if (line.equals("quit")) {
                        if (install != null) {
                            install.start();
                            ProcessHandle.current().children().forEach(child -> System.out.println(child.pid()));
                        }
                        return;
                    }
                    if (line.equals("probe")) {
                        if (!lease.isOpen() || open.getEntry("fabric.mod.json") == null || !Install.hash(jar).equals(original))
                            throw new AssertionError();
                    } else {
                        String url = args[2] + line;
                        var release = update.signed(fetch(url), fetch(url + ".sig"));
                        var stage = jar.resolveSibling("." + Brand.ID + "-updates").resolve(release.hash() + ".part");
                        if (!Files.exists(stage)) Files.write(stage, fetch(url + ".jar"));
                        install = update.prepare(release);
                    }
                    System.out.println("ok");
                }
            }
        }
    }

    private final class Game implements AutoCloseable {
        private final Process process;

        Game() throws Exception {
            var paths = new java.util.ArrayList<String>();
            for (var type : List.of(Player.class, Update.class, Brand.class, Gson.class))
                paths.add(Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
            process = new ProcessBuilder(ProcessHandle.current().info().command().orElseThrow(), "-Xms8m", "-Xmx48m",
                "-XX:+UseSerialGC", "-cp", String.join(File.pathSeparator, paths), Player.class.getName(), target.toString(),
                key, "http://127.0.0.1:" + server.getAddress().getPort() + "/").redirectError(ProcessBuilder.Redirect.INHERIT).start();
        }

        void send(String text) throws IOException {
            process.outputWriter().write(text + "\n");
            process.outputWriter().flush();
        }

        void expect(String reply) throws Exception {
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
            while (!process.inputReader().ready() && process.isAlive() && System.nanoTime() < end) Thread.sleep(20);
            assertTrue(process.inputReader().ready(), "Game did not respond");
            assertEquals(reply, process.inputReader().readLine());
        }

        void quit() throws Exception { send("quit"); done(); }

        void done() throws Exception {
            assertTrue(process.waitFor(10, TimeUnit.SECONDS));
            assertEquals(0, process.exitValue());
            process.inputReader().lines().mapToLong(Long::parseLong).forEach(pid -> ProcessHandle.of(pid).ifPresent(helpers::add));
        }

        @Override public void close() {
            if (process.isAlive()) process.destroyForcibly().onExit().join();
        }
    }

    private void check(String expected) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        while (!Install.hash(target).equals(expected) && System.nanoTime() < end) Thread.sleep(25);
        assertEquals(expected, Install.hash(target));
        assertEquals(expected, Files.readString(folder.resolve("receipt")));
        try (var next = new Game()) {
            next.expect(Brand.NAME + " updated to " + (expected.equals(first) ? "2.9.0" : "2.10.0") + ".");
            next.quit();
        }
        try (var again = new Game()) {
            again.expect("ready");
            again.quit();
        }
    }

    @Test void unavailableLeaseNeverAllowsAnInstall() throws Exception {
        Files.createDirectory(folder.resolve("games.lock"));
        var updater = new Update(target, "26.4.1", ROOT, key, (id, value) -> true);
        assertThrows(IOException.class, updater::playing);
        assertFalse(Files.exists(folder.resolve("receipt")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1970-01-01T00:00:00Z", "-"})
    void liveProcessWithAReusedNumberCannotBlockAnUpdate(String started) throws Exception {
        Files.writeString(folder.resolve("selected"), Install.hash(target) + " 2.9.0 " + ProcessHandle.current().pid() + " " + started);
        try (var game = new Game()) {
            game.expect("ready");
            game.send("2.9.0");
            game.expect("ok");
            game.quit();
        }
        check(first);
    }

    @Test void simultaneousQuitsUseOneRelease() throws Exception {
        try (var a = new Game(); var b = new Game()) {
            a.expect("ready");
            b.expect("ready");
            a.send("2.9.0");
            a.expect("ok");
            b.send("2.9.0");
            b.expect("ok");
            a.send("quit");
            b.send("quit");
            a.done();
            b.done();
        }
        check(first);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void lastExitReleasesTheLockEvenAfterACrash(boolean crash) throws Exception {
        try (var a = new Game(); var b = new Game()) {
            a.expect("ready");
            b.expect("ready");
            a.send("2.9.0");
            a.expect("ok");
            a.quit();
            Thread.sleep(1400);
            b.send("probe");
            b.expect("ok");
            assertFalse(Files.exists(folder.resolve("receipt")));
            if (!crash) b.quit();
        }
        check(first);
    }

    @Test void newerApprovalWhileWaitingSupersedesTheFirstWithoutInstallingIt() throws Exception {
        try (var a = new Game(); var b = new Game()) {
            a.expect("ready");
            b.expect("ready");
            a.send("2.9.0");
            a.expect("ok");
            a.quit();
            Thread.sleep(1400);
            b.send("probe");
            b.expect("ok");
            b.send("2.10.0");
            b.expect("ok");
            b.quit();
        }
        check(second);
        assertTrue(Files.isRegularFile(folder.resolve(first + ".part")));
    }
}
