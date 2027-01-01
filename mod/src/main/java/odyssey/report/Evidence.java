package odyssey.report;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

public final class Evidence {
    static final int START = 200_000, LAST = 1_800_000;
    private static final Pattern STAMP = Pattern.compile("^\\[[^\\]]*\\d\\d:\\d\\d:\\d\\d.*"), HOME = Pattern.compile("(?i)(?:[a-z]:)?([\\\\/]+)(users|home)[\\\\/]+[^\\\\/:\"'\\s]+"),
        SECRET = Pattern.compile("(?i)(bearer\\s+|--?[\\w.-]*(?:token|password|secret|session)[\\w.-]*[\\s=]+[\"']?|(?:token|password|secret|session id)[\"']?\\s*(?:is\\s+|[:=]\\s*)[\"']?)[^\\s\"',;]+"),
        NAMED = Pattern.compile("(?m)^(USER|USERNAME|LOGNAME|HOSTNAME|COMPUTERNAME|USERDOMAIN\\w*)=.*"),
        SIGNED = Pattern.compile("eyJ[\\w-]{8,}\\.[\\w-]+(?:\\.[\\w-]+)?"), MAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)*\\.[A-Za-z]{2,}\\b");

    private Evidence() {}

    public static Path crash(Path game) {
        Path newest = null;
        for (Path folder : new Path[] {game.resolve("crash-reports"), game}) {
            if (!Files.isDirectory(folder)) continue;
            try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "{crash-*.txt,hs_err_pid*.log}")) {
                for (Path file : files) if (newest == null || when(file) > when(newest)) newest = file;
            } catch (IOException | RuntimeException unreadable) { continue; }
        }
        return newest;
    }

    public static long when(Path file) {
        try { return Files.getLastModifiedTime(file).toMillis(); }
        catch (IOException gone) { return 0; }
    }

    public static byte[] read(Path file, String home) throws IOException {
        try (FileChannel in = FileChannel.open(file)) {
            long size = in.size();
            if (size <= START + LAST) return clean(part(in, 0, (int) size), home, false).getBytes(UTF_8);
            return (clean(part(in, 0, START), home, false) + "\n[...]\n" + clean(part(in, size - LAST, LAST), home, true)).getBytes(UTF_8);
        }
    }

    private static String part(FileChannel in, long from, int length) throws IOException {
        ByteBuffer bytes = ByteBuffer.allocate(length);
        while (bytes.hasRemaining() && in.read(bytes, from + bytes.position()) > 0) {}
        return new String(bytes.array(), 0, bytes.position(), UTF_8);
    }

    static String clean(String text, String home, boolean cut) {
        StringBuilder out = new StringBuilder(text.length());
        boolean chat = cut;
        for (String line : text.split("\\R", -1)) {
            if (STAMP.matcher(line).matches()) chat = false;
            chat |= line.contains("[CHAT");
            if (!chat) out.append(line).append('\n');
        }
        String clean = out.substring(0, Math.max(0, out.length() - 1));
        if (home != null && home.length() > 3) clean = clean.replace(home, "~").replace(home.replace('\\', '/'), "~").replace(home.replace("\\", "\\\\"), "~");
        clean = HOME.matcher(clean).replaceAll("~");
        clean = clean.replaceAll("hsperfdata_[^/\\\\\\s]+", "hsperfdata");
        clean = NAMED.matcher(clean).replaceAll("$1=[removed]");
        clean = SIGNED.matcher(SECRET.matcher(clean).replaceAll("$1[removed]")).replaceAll("[removed]");
        return MAIL.matcher(clean).replaceAll("[removed]");
    }
}
