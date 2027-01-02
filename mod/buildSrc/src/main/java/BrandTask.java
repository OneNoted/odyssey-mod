import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import javax.inject.Inject;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileSystemOperations;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.tomlj.Toml;
import org.tomlj.TomlArray;
import org.tomlj.TomlParseResult;
import org.tomlj.TomlTable;

@CacheableTask
public abstract class BrandTask extends DefaultTask {
    private static final int EMBLEM_SIZE = 12;
    private static final Color NAVY = new Color(0x060D20);

    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getBranding();

    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getTransport();

    @Input
    public abstract Property<String> getModVersion();

    @Input
    public abstract Property<String> getBuiltFor();

    @Input
    public abstract Property<String> getMinecraft();

    @Input
    public abstract Property<Integer> getJava();

    @Input
    public abstract ListProperty<String> getMixins();

    @OutputDirectory
    public abstract DirectoryProperty getSources();

    @OutputDirectory
    public abstract DirectoryProperty getResources();

    @Inject
    protected abstract FileSystemOperations getFiles();

    @TaskAction
    public void generate() throws IOException {
        getFiles().delete(old -> old.delete(getSources(), getResources()));
        TomlParseResult brand = Toml.parse(getBranding().get().getAsFile().toPath());
        if (brand.hasErrors()) throw new GradleException("branding.toml: " + brand.errors().getFirst());
        TomlParseResult wire = Toml.parse(getTransport().get().getAsFile().toPath());
        String name = text(brand, "name", ".{1,32}", "a name of up to 32 characters");
        String slug = text(brand, "slug", "[a-z][a-z0-9_-]{1,31}", "2 to 32 small letters, digits, - or _, starting with a letter");
        String command = text(brand, "command", "[a-z][a-z0-9_-]{0,15}", "1 to 16 small letters, digits, - or _");
        String server = text(brand, "server", "https://.+", "an address that starts with https://");
        int main = color(brand, "theme.main"), accent = color(brand, "theme.accent");
        if (URI.create(server).getHost() == null) throw wrong("server", server, "an address with a host name");

        String guilds = "";
        TomlArray homes = brand.getArrayOrEmpty("home_guild");
        for (int i = 0; i < homes.size(); i++) {
            TomlTable guild = homes.getTable(i);
            guilds += (i == 0 ? "" : ", ") + "new Guild(%s, %s)".formatted(quote(text(guild, "name", ".{3,30}", "the guild's full name")),
                quote(text(guild, "prefix", "[A-Za-z]{3,4}", "the guild's tag of 3 or 4 letters")));
        }

        write(getSources().get().getAsFile().toPath().resolve("odyssey/Brand.java"), """
            package odyssey;

            import java.util.List;

            public final class Brand {
                public record Guild(String name, String prefix) {}

                public static final String ID = %s, NAME = %s, COMMAND = %s, SERVER = %s, VERSION = %s, BUILT_FOR = %s;
                public static final int MAIN = 0x%08X, ACCENT = 0x%08X;
                public static final List<Guild> HOME = List.of(%s);

                public static final String VERSION_HEADER = %s, DOMAIN = %s;
                public static final String RELEASES = %s, UPDATE_KEY = %s, CURRENCY = %s;
                public static final int MILESTONE = %d;

                private Brand() {}
            }
            """.formatted(quote(slug), quote(name), quote(command), quote(server), quote(getModVersion().get()), quote(getBuiltFor().get()), main, accent, guilds,
                quote(wire.getString("version_header")),
                quote(wire.getString("proof_domain")), quote(brand.getString("updates.releases", () -> "")),
                quote(brand.getString("updates.key", () -> "")), quote(brand.getString("progression.currency.plural", () -> "coins")), brand.getLong("progression.milestone", () -> 0)));

        Path resources = getResources().get().getAsFile().toPath();
        write(resources.resolve("fabric.mod.json"), """
            {
              "schemaVersion": 1,
              "id": %s,
              "provides": ["odyssey-mod"],
              "version": %s,
              "name": %s,
              "description": %s,
              "license": "MIT",
              "icon": "assets/%s/icon.png",
              "environment": "client",
              "entrypoints": { "client": ["odyssey.game.Mod"] },
              "mixins": ["%s.mixins.json"],
              "depends": { "fabricloader": ">=0.18.4", "minecraft": %s, "java": ">=%d", "fabric-api": "*" }
            }
            """.formatted(quote(slug), quote(getModVersion().get()), quote(name), quote("Chat, accounts and settings for " + name + "."), slug, slug,
            quote(getMinecraft().get()), getJava().get()));
        write(resources.resolve(slug + ".mixins.json"), """
            {
              "required": false,
              "package": "odyssey.platform.mixin",
              "compatibilityLevel": "JAVA_21",
              "client": [%s],
              "injectors": { "defaultRequire": 0 }
            }
            """.formatted(getMixins().get().stream().map(BrandTask::quote).collect(Collectors.joining(", "))));
        write(resources.resolve("assets/" + slug + "/lang/en_us.json"), """
            { "key.category.%1$s.main": %2$s, "key.%1$s.settings": "Settings", "key.%1$s.find": "Lookup", "key.%1$s.uses": "What it is used for", "key.%1$s.pin": "Bookmark", "key.%1$s.hide": "Hide the items", "key.%1$s.map": "World map", "key.%1$s.hud": "Arrange the HUD", "key.%1$s.layout": "Next HUD layout", "key.%1$s.home": "Home" }
            """.formatted(slug, quote(name)));
        icon(emblem(brand), resources.resolve("assets/" + slug + "/icon.png"), new Color(main), new Color(accent));
    }

    private static void icon(List<String> emblem, Path target, Color main, Color accent) throws IOException {
        int dot = 8, margin = 16, size = 128;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D canvas = image.createGraphics();

        canvas.setColor(NAVY);
        canvas.fillRect(margin, 0, size - 2 * margin, size);
        canvas.fillRect(dot, dot, size - 2 * dot, size - 2 * dot);
        canvas.fillRect(0, margin, size, size - 2 * margin);

        canvas.setPaint(new GradientPaint(margin, 0, main, size - margin, 0, accent));
        for (int row = 0; row < EMBLEM_SIZE; row++) {
            for (int column = 0; column < EMBLEM_SIZE; column++) {
                if (emblem.get(row).charAt(column) == '#') canvas.fillRect(margin + column * dot, margin + row * dot, dot, dot);
            }
        }

        canvas.dispose();
        Files.createDirectories(target.getParent());
        ImageIO.write(image, "png", target.toFile());
    }

    private static List<String> emblem(TomlParseResult brand) {
        String wanted = "12 rows of 12 characters, # for a dot and . for nothing";
        String drawing = text(brand, "emblem", "(?s).+", wanted);
        List<String> rows = drawing.strip().lines().map(String::strip).toList();
        boolean complete = rows.size() == EMBLEM_SIZE && rows.stream().allMatch(row -> row.matches("[.#]{" + EMBLEM_SIZE + "}"));
        if (!complete) throw wrong("emblem", "\n" + String.join("\n", rows), wanted);
        return rows;
    }

    private static int color(TomlTable table, String key) {
        return 0xFF000000 | Integer.parseInt(text(table, key, "#[0-9A-Fa-f]{6}", "a colour such as #4F7DF3").substring(1), 16);
    }

    private static String text(TomlTable table, String key, String shape, String wanted) {
        String value = table.isString(key) ? table.getString(key) : null;
        if (value == null || !Pattern.matches(shape, value)) throw wrong(key, value, wanted);
        return value;
    }

    private static GradleException wrong(String key, String value, String wanted) {
        return new GradleException("branding.toml: " + key + " is " + (value == null ? "missing" : value) + ". It must be " + wanted + ".");
    }

    private static String quote(String text) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"', '\\' -> out.append('\\').append(c);
                case '\r' -> out.append("\\r");
                case '\n' -> out.append("\\n");
                default -> {
                    if (c < ' ' || c > '~') out.append("\\u%04x".formatted((int) c));
                    else out.append(c);
                }
            }
        }
        return out.append('"').toString();
    }

    private static void write(Path target, String text) throws IOException {
        Files.createDirectories(target.getParent());
        Files.writeString(target, text);
    }
}
