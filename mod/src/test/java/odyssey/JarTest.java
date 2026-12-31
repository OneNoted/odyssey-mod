package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

final class JarTest {
    private static final Set<String> HOOKS = Set.of("Accessor", "Invoker", "Inject", "ModifyArg", "ModifyReturnValue", "ModifyExpressionValue", "WrapMethod", "WrapOperation", "WrapWithCondition", "Unique", "Shadow", "Mixin", "Environment", "Local");
    private static final Set<String> OTHERS = Set.of("com/wynntils", "net/caffeinemc", "net/irisshaders", "net/vulkanmod", "kotlin/");

    record Jar(Path path, Map<String, ClassNode> classes, Map<String, byte[]> files) {
        @Override
        public String toString() { return path.getFileName().toString(); }
    }

    static Stream<Jar> jars() { return Stream.of(System.getProperty("jars").split(File.pathSeparator)).map(Path::of).map(JarTest::open); }

    private static Jar open(Path path) {
        Map<String, ClassNode> classes = new TreeMap<>();
        Map<String, byte[]> files = new HashMap<>();
        try (ZipFile zip = new ZipFile(path.toFile())) {
            for (var entry : zip.stream().filter(entry -> !entry.isDirectory()).toList()) {
                byte[] bytes = zip.getInputStream(entry).readAllBytes();
                if (!entry.getName().endsWith(".class")) files.put(entry.getName(), bytes);
                else {
                    ClassNode node = new ClassNode();
                    new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG);
                    classes.put(node.name, node);
                }
            }
        } catch (IOException missing) {
            throw new UncheckedIOException(missing);
        }
        return new Jar(path, classes, files);
    }

    private static List<AnnotationNode> notes(List<AnnotationNode> visible, List<AnnotationNode> invisible) {
        List<AnnotationNode> all = new ArrayList<>();
        if (visible != null) all.addAll(visible);
        if (invisible != null) all.addAll(invisible);
        return all;
    }

    private static String kind(AnnotationNode note) { return note.desc.substring(note.desc.lastIndexOf('/') + 1, note.desc.length() - 1); }

    private static Object value(AnnotationNode note, String key) {
        for (int i = 0; note.values != null && i < note.values.size(); i += 2) if (note.values.get(i).equals(key)) return note.values.get(i + 1);
        return null;
    }

    private static boolean mixin(ClassNode node) { return notes(node.visibleAnnotations, node.invisibleAnnotations).stream().anyMatch(note -> kind(note).equals("Mixin")); }

    @ParameterizedTest
    @MethodSource("jars")
    void updatesUseTheExactBuildTargetOfEachJar(Jar jar) {
        var brand = jar.classes.get("odyssey/Brand");
        String target = (String) brand.fields.stream().filter(field -> field.name.equals("BUILT_FOR")).findFirst().orElseThrow().value;
        assertTrue(jar.path.getFileName().toString().startsWith(Brand.ID + "-" + target + "-"));
        var updater = jar.classes.get("odyssey/game/Updates");
        assertTrue(updater.methods.stream().flatMap(method -> java.util.Arrays.stream(method.instructions.toArray()))
            .anyMatch(instruction -> instruction instanceof LdcInsnNode constant && target.equals(constant.cst)));
    }

    @ParameterizedTest
    @MethodSource("jars")
    void hooksAreOptionalSharedAndNamed(Jar jar) {
        Map<Object, String> owners = new HashMap<>();
        int hooks = 0;
        for (ClassNode node : jar.classes.values()) {
            if (!mixin(node)) continue;
            for (AnnotationNode note : notes(node.visibleAnnotations, node.invisibleAnnotations)) {
                if (!kind(note).equals("Mixin")) continue;
                for (String key : List.of("value", "targets")) if (value(note, key) instanceof List<?> targets)
                    for (Object target : targets) assertEquals(null, owners.put(target.toString(), node.name), "Two mixins for " + target);
            }
            for (MethodNode method : node.methods) {
                for (AnnotationNode note : notes(method.visibleAnnotations, method.invisibleAnnotations)) {
                    assertTrue(HOOKS.contains(kind(note)), node.name + "." + method.name + " uses @" + kind(note));
                    if (Set.of("Accessor", "Invoker", "Unique", "Shadow").contains(kind(note))) continue;
                    hooks++;
                    assertEquals(0, value(note, "require"), node.name + "." + method.name + " must say require = 0");
                    assertTrue(method.name.contains("odyssey$"), node.name + "." + method.name + " needs our prefix");
                }
            }
        }
        assertTrue(hooks >= 2, "The lint found no hooks, so it checks nothing");
        String config = text(jar, jar.files.keySet().stream().filter(name -> name.endsWith(".mixins.json")).findFirst().orElseThrow());
        assertTrue(config.contains("\"required\": false") && config.contains("\"defaultRequire\": 0"), config);
        assertEquals(jar.classes.values().stream().filter(JarTest::mixin).count(), Pattern.compile("Mixin\"").matcher(config).results().count(), "Every mixin is listed");
    }

    @ParameterizedTest
    @MethodSource("jars")
    void nothingIsCancelledAndNothingForeignIsTouched(Jar jar) {
        for (ClassNode node : jar.classes.values()) {
            for (MethodNode method : node.methods) {
                for (AbstractInsnNode code : method.instructions) {
                    String where = node.name + "." + method.name;
                    String owner = code instanceof MethodInsnNode call ? call.owner : code instanceof FieldInsnNode field ? field.owner : code instanceof TypeInsnNode type ? type.desc : "";
                    assertTrue(!owner.startsWith("org/lwjgl"), where + " calls the graphics library directly");
                    assertTrue(OTHERS.stream().noneMatch(owner::startsWith), where + " touches " + owner);
                    if (node.name.startsWith("odyssey/ui/") || node.name.startsWith("odyssey/settings/") || node.name.startsWith("odyssey/lookup/") || node.name.startsWith("odyssey/map/") || node.name.startsWith("odyssey/sidebar/") || node.name.startsWith("odyssey/level/") || node.name.startsWith("odyssey/home/") || node.name.startsWith("odyssey/shop/"))
                        assertTrue(owner.isEmpty() || !owner.startsWith("net/") && !owner.startsWith("com/mojang/"), where + " needs Minecraft: " + owner);
                    if (code instanceof MethodInsnNode call && call.owner.contains("spongepowered")) assertTrue(!call.name.equals("cancel") && !call.name.equals("setReturnValue"), where + " cancels");
                    if (code instanceof MethodInsnNode call && call.name.equals("profileResolver") | call.name.matches("fetchProfile|fetchById|fetchByName|fetchByNameOrId")) assertEquals("odyssey/game/Heads.lookup", where, "players are only looked up in one place");
                    if (code instanceof MethodInsnNode call && call.name.equals("getConfigDir")) assertEquals("odyssey/game/Mod.<clinit>", where, "ask Folders for a path instead");
                    if (code instanceof LdcInsnNode constant) assertTrue(node.name.equals("odyssey/lookup/Tooltip") || !Integer.valueOf(0x55FFFF).equals(constant.cst) && !Integer.valueOf(0xFF55FFFF).equals(constant.cst), where + " uses the guild colour");
                }
            }
        }
    }

    @Test
    void onlyTheBrandingFileNamesTheGuild() throws IOException {
        List<String> names = new ArrayList<>();
        Matcher matcher = Pattern.compile("(?m)^(?:name|slug|prefix)\\s*=\\s*\"([^\"]+)\"").matcher(Files.readString(Path.of(System.getProperty("branding"))));
        while (matcher.find()) names.add(Pattern.quote(matcher.group(1)));
        assertTrue(names.size() >= 4);
        Pattern named = Pattern.compile("(?i)\\b(" + String.join("|", names) + ")\\b");
        try (Stream<Path> files = Files.walk(Path.of("src"))) {
            for (Path file : files.filter(file -> file.toString().matches(".*\\.(java|json|[vf]sh)")).toList()) {
                Matcher found = named.matcher(Files.readString(file).replaceAll("\\bodyssey(?=[.$/;\\\\]|-play)", ""));
                assertTrue(!found.find(), () -> file + " names " + found.group());
            }
        }
    }

    @ParameterizedTest
    @MethodSource("jars")
    void theJarIsSmallAndOurs(Jar jar) throws IOException {
        long size = Files.size(jar.path);
        assertTrue(size < 1024 * 1024, size + " bytes");
        for (String name : jar.files.keySet()) assertTrue(name.matches("fabric\\.mod\\.json|[a-z0-9_-]+\\.mixins\\.json|META-INF/MANIFEST\\.MF|LICENSE_.*|NOTICE_.*|assets/[a-z0-9_-]+/(icon\\.png|peaks\\.png|lang/en_us\\.json|shaders/(ui\\.[vf]sh|sky\\.fsh)|font/chat\\.json|textures/font/[a-z]+\\.png)|[a-z0-9_-]*refmap\\.json"), "Unexpected file " + name);
        for (String name : jar.classes.keySet()) assertTrue(name.startsWith("odyssey/"), name);
    }

    @ParameterizedTest
    @MethodSource("jars")
    void theMountainsNameTheirSource(Jar jar) {
        String notice = jar.files.keySet().stream().filter(name -> name.matches("NOTICE_.*swisstopo")).findFirst().orElseThrow(() -> new AssertionError("The notice for the terrain data is missing"));
        assertTrue(text(jar, notice).contains("©swisstopo") && text(jar, notice).contains("peaks.png"), text(jar, notice));
    }

    private static String text(Jar jar, String name) { return new String(jar.files.get(name), StandardCharsets.UTF_8); }
}
