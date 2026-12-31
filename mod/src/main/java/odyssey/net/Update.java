package odyssey.net;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.lang.module.ModuleDescriptor.Version;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.zip.ZipFile;
import odyssey.Brand;

public final class Update {
    public static final class Switch {
        private volatile boolean enabled;
        private boolean started, opened;
        private volatile String accepted;

        public record Work(boolean receipt, boolean check) {}

        public Work plan(boolean configured, String mode) {
            var work = new Work(!opened, start(configured && !"Off".equals(mode)));
            opened = true;
            return work;
        }

        public void accept(String version) { accepted = version; }

        public boolean allowed(String mode, String version) {
            return "When I quit".equals(mode) || "Ask first".equals(mode) && version != null && version.equals(accepted);
        }
        public boolean enabled() { return enabled; }
        public boolean start(boolean on) {
            enabled = on;
            if (!on || started) return false;
            started = true;
            return true;
        }
    }

    static final String MANIFEST = "update-%s.manifest";
    private static final Set<String> HOSTS = Set.of("github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com");
    private static final Set<String> DEPS = Set.of("minecraft", "java", "fabric-api", "fabricloader");
    private static final int MAX = 32 * 1024 * 1024;
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final class Web { static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(TIMEOUT).build(); }
    private final String base, minecraft, key;
    private final Path target, folder;
    private final BiPredicate<String, String> compatible;
    private final Set<String> rejected = new java.util.HashSet<>();

    public static int retry(int seconds) { return Math.min(3600, Math.max(60, seconds * 2)); }

    static String candidate(byte[] manifest) {
        for (String line : new String(manifest, StandardCharsets.UTF_8).split("\n"))
            if (line.startsWith("version=") && line.length() <= 40) return line.substring(8);
        return "";
    }

    boolean blocked(byte[] manifest) { return rejected.contains(candidate(manifest)); }

    Release signed(byte[] manifest, byte[] signature) throws Exception {
        try { return verify(manifest, signature); }
        catch (Exception failed) { rejected.add(candidate(manifest)); throw failed; }
    }

    public Update(Path target, String minecraft, String releases, String key, BiPredicate<String, String> compatible) {
        this.target = target.toAbsolutePath();
        this.minecraft = minecraft;
        this.base = releases.replaceFirst("/+$", "") + "/";
        this.key = key;
        this.compatible = compatible;
        folder = this.target.resolveSibling("." + Brand.ID + "-updates");
    }

    public record Release(String version, URI url, int size, String hash, String metadata, Map<String, String> depends) {}

    private static void require(boolean valid) throws IOException {
        if (!valid) throw new IOException("Unverified update");
    }

    Release verify(byte[] bytes, byte[] signature) throws Exception {
        require(bytes.length > 0 && bytes.length <= 16384 && signature.length == 64);
        var verifier = Signature.getInstance("Ed25519");
        verifier.initVerify(KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(key.strip()))));
        verifier.update(bytes);
        require(verifier.verify(signature));
        var fields = new HashMap<String, String>();
        for (String line : new String(bytes, StandardCharsets.UTF_8).split("\n")) {
            int at = line.indexOf('=');
            require(at > 0 && fields.put(line.substring(0, at), line.substring(at + 1)) == null);
        }
        require("1".equals(fields.remove("format")));
        String version = fields.remove("version");
        require(version != null && version.matches("(0|[1-9][0-9]{0,8})(\\.(0|[1-9][0-9]{0,8})){2}"));
        String url = base + "download/v" + version + "/" + Brand.ID + "-" + minecraft + ".jar";
        require(url.equals(fields.remove("url")));
        int size = Integer.parseInt(fields.remove("size"));
        require(size > 0 && size <= MAX);
        String hash = fields.remove("sha256"), metadata = fields.remove("metadataSha256");
        require(hash.matches("[0-9a-f]{64}") && metadata.matches("[0-9a-f]{64}"));
        var depends = new HashMap<String, String>();
        for (String id : DEPS) {
            String predicate = fields.remove("requires." + id);
            require(predicate != null && compatible.test(id, predicate));
            depends.put(id, predicate);
        }
        require(fields.isEmpty());
        return new Release(version, URI.create(url), size, hash, metadata, Map.copyOf(depends));
    }

    void validate(Path jar, Release release) throws Exception {
        require(Files.size(jar) == release.size && Install.hash(jar).equals(release.hash));
        byte[] raw = metadata(jar);
        require(Install.digest(raw).equals(release.metadata));
        var json = Server.JSON.fromJson(new String(raw, StandardCharsets.UTF_8), JsonObject.class);
        require(Brand.ID.equals(json.get("id").getAsString()) && release.version.equals(json.get("version").getAsString())
            && "client".equals(json.get("environment").getAsString()) && Server.JSON.toJsonTree(release.depends).equals(json.get("depends")));
    }

    private static byte[] metadata(Path jar) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var entry = zip.getEntry("fabric.mod.json");
            require(entry != null && entry.getSize() > 0 && entry.getSize() <= 16384);
            byte[] raw = zip.getInputStream(entry).readNBytes(16385);
            require(raw.length == entry.getSize());
            return raw;
        }
    }

    private HttpResponse<java.io.InputStream> get(URI uri, long offset) throws Exception {
        for (int i = 0; i <= 5; i++) {
            require("https".equals(uri.getScheme()) && HOSTS.contains(uri.getRawAuthority()));
            var req = HttpRequest.newBuilder(uri).timeout(TIMEOUT).header("User-Agent", "guild-mod/" + Brand.VERSION);
            if (offset > 0) req.header("Range", "bytes=" + offset + "-");
            var result = Web.HTTP.send(req.build(), HttpResponse.BodyHandlers.ofInputStream());
            if (result.statusCode() / 100 != 3) return result;
            result.body().close();
            uri = uri.resolve(result.headers().firstValue("location").orElseThrow());
        }
        throw new IOException();
    }

    private byte[] bytes(String name, int maximum) throws Exception {
        var result = get(URI.create(base + "latest/download/" + name), 0);
        try (var body = new Download(result.body())) {
            if (result.statusCode() == 404) return null;
            require(result.statusCode() == 200);
            return body.readNBytes(maximum + 1);
        }
    }

    private void download(Path stage, Release release) throws Exception {
        require(!Files.isSymbolicLink(stage));
        long offset = Files.exists(stage) ? Files.size(stage) : 0;
        if (offset == release.size && Install.hash(stage).equals(release.hash)) return;
        if (offset >= release.size) offset = 0;
        var answer = get(release.url, offset);
        try (var body = new Download(answer.body())) {
            if (answer.statusCode() == 200) offset = 0;
            else require(answer.statusCode() == 206 && answer.headers().firstValue("Content-Range").orElse("")
                .equals("bytes " + offset + "-" + (release.size - 1) + "/" + release.size));
            try (var file = Files.newOutputStream(stage, StandardOpenOption.CREATE, LinkOption.NOFOLLOW_LINKS,
                offset == 0 ? StandardOpenOption.TRUNCATE_EXISTING : StandardOpenOption.APPEND)) {
                byte[] block = new byte[16384];
                for (int n; (n = body.read(block)) >= 0;) {
                    offset += n;
                    require(offset <= release.size);
                    file.write(block, 0, n);
                }
            }
        }
    }

    private static String read(Path file, int limit) {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return "";
        try (var input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] data = input.readNBytes(limit + 1);
            return data.length > limit ? "" : new String(data, StandardCharsets.UTF_8);
        } catch (IOException ignored) { return ""; }
    }

    private boolean consume(Path directory, boolean previous, String running) {
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) return false;
        Path receipt = directory.resolve(previous ? "installed.txt" : "receipt");
        if (previous && !running.equals(read(receipt, 128).strip())) return false;
        String hash = read(previous ? directory.resolve("installed.sha256") : receipt, 64);
        try {
            if (hash.length() != 64 || !Install.hash(target).equals(hash)) return false;
            var json = Server.JSON.fromJson(new String(metadata(target), StandardCharsets.UTF_8), JsonObject.class);
            return running.equals(json.get("version").getAsString()) && Files.deleteIfExists(receipt);
        } catch (Exception unavailable) { return false; }
    }

    public String notice(String running) {
        String notice = installed(running) ? Brand.NAME + " updated to " + running + "." : null;
        if (!duplicate()) return notice;
        return (notice == null ? "" : notice + "\n") + "You can delete the old " + Brand.NAME + " file in your mods folder.";
    }

    private boolean duplicate() {
        try (var files = Files.newDirectoryStream(target.getParent())) {
            for (Path file : files) try {
                String name = file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
                if (!name.endsWith(".jar") || !name.contains(Brand.ID) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                    || Files.isSameFile(file, target)) continue;
                var json = Server.JSON.fromJson(new String(metadata(file), StandardCharsets.UTF_8), JsonObject.class);
                if (new JsonPrimitive(Brand.ID).equals(json.get("id")) && fits(json.getAsJsonObject("depends"))) return true;
            } catch (IOException | RuntimeException ignored) {}
        } catch (IOException | RuntimeException ignored) {}
        return false;
    }

    private boolean fits(JsonObject depends) {
        if (depends == null || !depends.has("minecraft")) return true;
        var versions = depends.get("minecraft");
        var choices = versions.isJsonArray() ? versions.getAsJsonArray().asList() : java.util.List.of(versions);
        return choices.stream().anyMatch(value -> value instanceof JsonPrimitive version && version.isString()
            && compatible.test("minecraft", version.getAsString()));
    }

    private boolean installed(String running) {
        Path legacy = target.resolveSibling("." + Brand.ID + "-update");
        if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) return consume(legacy, true, running);
        try (var reader = Install.open(folder.resolve("receipt.lock"))) {
            reader.lock();
            return consume(folder, false, running) | consume(legacy, true, running);
        } catch (IOException unavailable) { return false; }
    }

    public Release check(java.util.function.Predicate<String> newer) throws Exception {
        if (key.isBlank() || base.equals("/")) return null;
        require(base.matches("https://github\\.com/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+/releases/"));
        String name = MANIFEST.formatted(minecraft);
        byte[] manifest = bytes(name, 16384);
        if (manifest == null || blocked(manifest)) return null;
        byte[] sig = bytes(name + ".sig", 64);
        if (sig == null) return null;
        var release = signed(manifest, sig);
        return newer.test(release.version) ? release : null;
    }

    public java.nio.channels.FileChannel playing() throws IOException {
        Files.createDirectories(folder);
        require(Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS));
        var games = Install.open(folder.resolve("games.lock"));
        try {
            require(games.lock(0, Long.MAX_VALUE, true).isShared());
            return games;
        } catch (IOException | RuntimeException failed) {
            games.close();
            throw failed;
        }
    }

    public record Prepared(ProcessBuilder helper, Path folder, String oldHash, String version) {
        public void start() throws IOException {
            try (var gate = Install.open(folder.resolve("launch.lock"))) {
                gate.lock();
                String[] prior = Install.selected(folder).split(" ");
                if (prior.length == 4 && prior[0].equals(oldHash) && !prior[3].equals("-")
                    && prior[1].matches("[0-9]{1,9}([.][0-9]{1,9}){2}") && prior[2].matches("[1-9][0-9]{0,17}")
                    && ProcessHandle.of(Long.parseLong(prior[2])).filter(ProcessHandle::isAlive).map(Install::started).filter(prior[3]::equals).isPresent()
                    && Version.parse(prior[1]).compareTo(Version.parse(version)) >= 0) return;
                var process = helper.start();
                Files.writeString(folder.resolve("selected"), oldHash + " " + version + " " + process.pid() + " " + Install.started(process.toHandle()),
                    LinkOption.NOFOLLOW_LINKS, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            }
        }
    }

    public Prepared prepare(Release release) throws Exception {
        Files.createDirectories(folder);
        require(Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS));
        try (var writer = Install.open(folder.resolve("prepare.lock"))) {
            writer.lock();
            return stage(release);
        }
    }

    private Prepared stage(Release release) throws Exception {
        Path stage = folder.resolve(release.hash + ".part");
        String old = Install.hash(target);
        download(stage, release);
        require(Files.size(stage) == release.size);
        try { validate(stage, release); }
        catch (Exception failed) {
            rejected.add(release.version);
            Files.deleteIfExists(stage);
            throw failed;
        }
        Path helper = folder.resolve("installer.bin");
        if (!Files.isRegularFile(helper, LinkOption.NOFOLLOW_LINKS) || !Install.hash(helper).equals(old))
            Files.copy(target, helper, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        require(Install.hash(helper).equals(old));
        String java = ProcessHandle.current().info().command().orElseThrow();
        var command = new ProcessBuilder(java, "-Xms8m", "-Xmx32m", "-XX:+UseSerialGC", "-cp", helper.getFileName().toString(),
            Install.class.getName(), target.toString(), stage.toString(), old, release.hash, release.version)
            .directory(folder.toFile());
        return new Prepared(command, folder, old, release.version);
    }
}
