package odyssey;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;

public final class Unchanged implements ExecutionCondition {
    private record Known(String digest, Set<String> uses) {}

    private static final String KEPT = System.getProperty("unchanged");
    private static final Pattern OURS = Pattern.compile("odyssey\\p{Punct}[\\w$/.]+");
    private static final Map<String, Known> CLASSES = new HashMap<>();
    private static String around;

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
        if (KEPT == null || context.getTestMethod().isPresent() || context.getTestClass().isEmpty()) return ConditionEvaluationResult.enabled("");
        String name = context.getRequiredTestClass().getName();
        Path passed = Path.of(KEPT, name);
        try {
            String now = print(name.replace('.', '/'));
            if (Files.exists(passed) && Files.readString(passed).equals(now)) return ConditionEvaluationResult.disabled("Nothing it uses has changed since it passed");
            Files.writeString(Files.createDirectories(passed.getParent()).resolve(name + ".new"), now);
        } catch (IOException | NoSuchAlgorithmException unknown) {
            return ConditionEvaluationResult.enabled(unknown.toString());
        }
        return ConditionEvaluationResult.enabled("");
    }

    private static synchronized String print(String test) throws IOException, NoSuchAlgorithmException {
        if (around == null) around = around();
        Map<String, String> found = new TreeMap<>();
        var open = new ArrayDeque<>(List.of(test));
        while (!open.isEmpty()) {
            String name = open.pop();
            if (found.containsKey(name)) continue;
            Known known = CLASSES.containsKey(name) ? CLASSES.get(name) : read(name);
            CLASSES.put(name, known);
            found.put(name, known.digest);
            open.addAll(known.uses);
        }
        return digest((around + found).getBytes());
    }

    private static Known read(String name) throws IOException, NoSuchAlgorithmException {
        try (InputStream file = Unchanged.class.getResourceAsStream("/" + name + ".class")) {
            if (file == null) return new Known("", Set.of());
            byte[] bytes = file.readAllBytes();
            Set<String> uses = new HashSet<>();
            var in = new DataInputStream(new ByteArrayInputStream(bytes));
            in.skipNBytes(8);
            for (int left = in.readUnsignedShort() - 1; left > 0; left--) {
                int kind = in.readUnsignedByte();
                switch (kind) {
                    case 1 -> OURS.matcher(in.readUTF()).results().map(MatchResult::group).map(text -> text.replace('.', '/')).forEach(uses::add);
                    case 5, 6 -> {
                        in.skipNBytes(8);
                        left--;
                    }
                    case 7, 8, 16, 19, 20 -> in.skipNBytes(2);
                    case 15 -> in.skipNBytes(3);
                    default -> in.skipNBytes(4);
                }
            }
            return new Known(digest(bytes), uses);
        }
    }

    private static String around() throws IOException, NoSuchAlgorithmException {
        Map<String, String> files = new TreeMap<>(Map.of("java", System.getProperty("java.version")));
        for (String part : System.getProperty("java.class.path").split(java.io.File.pathSeparator)) {
            if (Files.isDirectory(Path.of(part))) add(files, Path.of(part));
            else files.put(Path.of(part).getFileName().toString(), "");
        }
        Path frames = Path.of(System.getProperty("frames"));
        for (Path one : List.of(frames, frames.resolveSibling("../v2"), Path.of(System.getProperty("branding")), Path.of(System.getProperty("goldens")), Path.of("src/test/hosts"))) add(files, one);
        return files.toString();
    }

    private static void add(Map<String, String> files, Path from) throws IOException, NoSuchAlgorithmException {
        try (Stream<Path> all = Files.walk(from)) {
            for (Path file : all.filter(one -> Files.isRegularFile(one) && !one.toString().endsWith(".class")).toList()) files.put(from.getFileName() + "/" + from.relativize(file), digest(Files.readAllBytes(file)));
        }
    }

    private static String digest(byte[] bytes) throws NoSuchAlgorithmException { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
}
