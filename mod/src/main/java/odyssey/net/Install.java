package odyssey.net;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.HexFormat;

public final class Install {
    private Install() {}

    static String digest(byte[] raw) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw));
    }

    static String hash(Path file) throws Exception {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 32L * 1024 * 1024) throw new IOException();
        var hash = MessageDigest.getInstance("SHA-256");
        try (var input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] block = new byte[16384];
            for (int n; (n = input.read(block)) >= 0;) hash.update(block, 0, n);
        }
        return HexFormat.of().formatHex(hash.digest());
    }

    static FileChannel open(Path file) throws IOException {
        return FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
    }

    static void swap(Path target, Path stage, String oldHash, String newHash) throws Exception {
        if (!hash(target).equals(oldHash) || !hash(stage).equals(newHash)) throw new IOException("Update changed");
        Files.writeString(stage.resolveSibling("receipt"), newHash, LinkOption.NOFOLLOW_LINKS,
            StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        Files.move(stage, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    static String selected(Path folder) throws IOException {
        Path file = folder.resolve("selected");
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return "";
        try (var input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            return new String(input.readNBytes(160), java.nio.charset.StandardCharsets.US_ASCII);
        }
    }

    static String started(ProcessHandle process) {
        return process.info().startInstant().map(Object::toString).orElse("-");
    }

    private static boolean selected(Path folder, String ticket) throws IOException {
        String current = selected(folder);
        return current.equals(ticket + "-") || current.equals(ticket + started(ProcessHandle.current()));
    }

    public static void main(String[] args) {
        Path target = Path.of(args[0]), stage = Path.of(args[1]), folder = stage.getParent();
        String ticket = args[2] + " " + args[4] + " " + ProcessHandle.current().pid() + " ";
        try (var games = open(folder.resolve("games.lock")); var gate = open(folder.resolve("launch.lock"))) {
            while (games.tryLock() == null) {
                try (var lock = gate.lock()) {
                    if (!lock.isValid() || !selected(folder, ticket)) return;
                }
                Thread.sleep(1000);
            }
            gate.lock();
            if (!selected(folder, ticket)) return;
            retry(() -> { swap(target, stage, args[2], args[3]); return null; }, 1000);
        } catch (Exception unavailable) {
            System.exit(1);
        }
    }

    static void retry(java.util.concurrent.Callable<Void> swap, long pause) throws Exception {
        for (int attempt = 1; ; attempt++) {
            try { swap.call(); return; }
            catch (java.nio.file.AtomicMoveNotSupportedException unsupported) { throw unsupported; }
            catch (java.nio.file.FileSystemException busy) {
                if (attempt == 30) throw busy;
                Thread.sleep(pause);
            }
        }
    }
}
