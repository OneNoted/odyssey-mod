import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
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
                public static final String[] EMBLEM = {%s};
                public static final List<Guild> HOME = List.of(%s);

                public static final String VERSION_HEADER = %s, DOMAIN = %s;
                public static final String RELEASES = %s, UPDATE_KEY = %s, CURRENCY = %s;
                public static final int MILESTONE = %d;

                private Brand() {}
            }
            """.formatted(quote(slug), quote(name), quote(command), quote(server), quote(getModVersion().get()), quote(getBuiltFor().get()), main, accent, brand.getString("emblem").strip().lines().map(String::strip).map(BrandTask::quote).collect(java.util.stream.Collectors.joining(", ")), guilds,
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
        icon(brand, resources.resolve("assets/" + slug + "/icon.png"), main, accent);
    }

    private static void icon(TomlParseResult brand, Path target, int main, int accent) throws IOException {
        List<String> rows = new ArrayList<>(text(brand, "emblem", "(?s).+", "12 rows of 12 characters, # for a dot").strip().lines().map(String::strip).toList());
        if (rows.size() != 12 || rows.stream().anyMatch(row -> !row.matches("[.#]{12}"))) throw wrong("emblem", "\n" + String.join("\n", rows), "12 rows of 12 characters, # for a dot and . for nothing");
        BufferedImage image = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 128; x++) {
                int dx = Math.floorDiv(x - 16, 8), dy = Math.floorDiv(y - 16, 8), edge = Math.min(Math.min(x, 127 - x) / 8 + Math.min(y, 127 - y) / 8, 3);
                boolean dot = dx >= 0 && dy >= 0 && dx < 12 && dy < 12 && rows.get(dy).charAt(dx) == '#';
                image.setRGB(x, y, edge < 2 ? 0 : dot ? mix(main, accent, (x - 16) / 96.0) : 0xFF060D20);
            }
        }
        Files.createDirectories(target.getParent());
        ImageIO.write(image, "png", target.toFile());
    }

    private static int mix(int a, int b, double k) {
        int out = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) out = out << 8 | (int) Math.round((a >> shift & 255) * (1 - k) + (b >> shift & 255) * k);
        return out;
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
