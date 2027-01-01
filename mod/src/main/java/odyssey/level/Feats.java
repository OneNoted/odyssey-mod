package odyssey.level;

import java.util.regex.Pattern;

public final class Feats {
    private static final Pattern CODES = Pattern.compile("§(#[0-9a-f]{8}|.)"), ODD = Pattern.compile("[^!-~]+");
    private static final Pattern RAID = Pattern.compile(".+ finished .+ and claimed .+ Guild Experience.*");
    private static final Pattern TOWER = Pattern.compile("\\[[^]]+] .+ Tower - .+\\(.+%\\) - .+");
    private static final long FOUGHT = 60_000_000_000L;
    private long tower = -FOUGHT;
    private boolean fighting;

    private static String plain(String text) { return ODD.matcher(CODES.matcher(text).replaceAll("")).replaceAll(" ").strip(); }

    public void boss(String name, long now) {
        if (!TOWER.matcher(plain(name)).matches()) return;
        tower = now;
        fighting = true;
    }

    public String chat(String text, String names, String player, long now) {
        String line = plain(text);
        if (line.equals("Event Completed")) return "world";
        if (line.startsWith("Lootrun Completed!")) return "lootrun";
        if (line.contains("Territory Captured")) {
            boolean fought = fighting && now - tower < FOUGHT;
            fighting = false;
            return fought ? "war" : null;
        }
        return RAID.matcher(line).matches() && Pattern.compile("(?<!\\w)" + Pattern.quote(player) + "(?!\\w)").matcher(line.substring(0, line.indexOf(" finished ")) + " " + names).find() ? "raid" : null;
    }
}
