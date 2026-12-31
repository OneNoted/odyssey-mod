package odyssey.settings;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.function.Consumer;
import odyssey.Brand;
import odyssey.chat.Media;

public final class Folders {
    private final Path config, cache, map;

    public Folders(Path game, Path config) {
        this.config = config;
        cache = game.resolve("." + Brand.ID + "-cache");
        map = game.resolve("." + Brand.ID + "-map");
    }

    public Path settings() { return config.resolve(Brand.ID + ".json"); }
    public Path pins() { return config.resolve(Brand.ID).resolve("pins.json"); }
    public Path hud() { return config.resolve(Brand.ID).resolve("hud.txt"); }
    public Path bookmarks() { return config.resolve(Brand.ID).resolve("bookmarks.txt"); }
    public Path lookup() { return cache.resolve("lookup.bin"); }
    public Path heads() { return cache.resolve("heads.txt"); }
    public Path home() { return cache.resolve("home.txt"); }
    public Path level() { return cache.resolve("level"); }
    public Path places() { return cache.resolve("places.bin"); }
    public Path land() { return cache.resolve("land"); }
    public Path pictures() { return cache.resolve("pictures"); }
    public Path painted() { return map.resolve("painted.bin"); }

    public void sweep(Consumer<String> problems) {
        Path old = config.resolve(Brand.ID);
        if (!Files.isDirectory(old, LinkOption.NOFOLLOW_LINKS)) return;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(old)) {
            for (Path file : files) switch (file.getFileName().toString()) {
                case "lookup.bin", "lookup.properties", "painted.bin", "heads.txt" -> delete(file, problems);
                case "pictures" -> pictures(file, problems);
                default -> {}
            }
        } catch (IOException | RuntimeException failed) {
            problems.accept("Could not look for old caches: " + failed.getMessage());
        }
    }

    private static void pictures(Path folder, Consumer<String> problems) throws IOException {
        if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) return;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder)) {
            for (Path file : files) if (Media.ours(file)) delete(file, problems);
        }
        try (DirectoryStream<Path> left = Files.newDirectoryStream(folder)) {
            if (left.iterator().hasNext()) return;
        }
        Files.delete(folder);
    }

    private static void delete(Path file, Consumer<String> problems) {
        try {
            if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) Files.delete(file);
        } catch (IOException failed) {
            problems.accept("Could not delete the old cache " + file.getFileName() + ": " + failed.getMessage());
        }
    }
}
