package odyssey.preview;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import odyssey.level.Progress;
import odyssey.lookup.Catalogue;
import odyssey.map.Owners;
import odyssey.map.Painted;
import odyssey.ui.Color;

public final class Invented {
    private static final String[] FIRST = {"Amber", "Bramble", "Cinder", "Dusk", "Ember", "Frost", "Gale", "Hollow", "Iron", "Juniper", "Kelp", "Larch"}, LAST = {"song", "reach", "fall", "bite", "wake", "root", "spark", "tide"};
    private static final String[] TIERS = {"mythic", "fabled", "legendary", "rare", "unique", "set", "normal"}, ELEMENTS = {"Earth", "Thunder", "Water", "Fire", "Air"}, SKILLS = {"strength", "dexterity", "intelligence", "defence", "agility"};
    private static final String[][] SORTS = {{"weapon", "bow", "bow"}, {"weapon", "spear", "trident"}, {"weapon", "wand", "blaze_rod"}, {"armour", "helmet", "iron_helmet"}, {"armour", "boots", "golden_boots"}, {"accessory", "ring", "gold_nugget"}};

    private Invented() {}

    private static byte[] json(Object value) { return new Gson().toJson(value).getBytes(StandardCharsets.UTF_8); }
    private static Map<String, Integer> range(int min, int max) { return Map.of("min", min, "max", max, "minimum", min, "maximum", max); }

    public static Progress progress() {
        return new Progress(34, 81_300, 78_000, 83_200, 1240, 15, 2, List.of(new Progress.Card("a", "lamp", "Two lamps", 1, 2, false), new Progress.Card("b", "boat", "Three crossings", 0, 3, false), new Progress.Card("c", "bell", "One bell", 1, 1, true)), Map.of());
    }

    private static List<Object> markers(Random dice) {
        String[][] sorts = {{"Tower", "Content_Raid.png"}, {"Mine", "Content_Dungeon.png"}, {"Errand", "Content_Quest.png"}, {"Ferry", "Special_FastTravel.png"}, {"Smith", "NPC_Blacksmith.png"}, {"Tailor", "Profession_Tailoring.png"}};
        List<Object> out = new ArrayList<>(List.of(Map.of("name", "Old Mill", "icon", "Content_Dungeon.png", "x", -600, "y", 60, "z", -2360)));
        for (int i = 0; i < 180; i++) {
            String[] sort = sorts[i < 3 ? 0 : i < 14 ? 1 : 2 + i % 4];
            out.add(Map.of("name", FIRST[i % 12] + " " + sort[0], "icon", sort[1], "x", -1500 + dice.nextInt(1900), "y", 60, "z", -3000 + dice.nextInt(1360)));
        }
        return out;
    }

    public static Painted land() {
        try {
            int[] palette = new int[256], bases = {0, 0xFF3C8A4A, 0xFF9AD2E8, 0xFF7FA6B8, 0xFF5E7F63, 0xFFB08C5A};
            for (int i = 4; i < bases.length * 4; i++) palette[i] = Color.mix(0xFF000000, bases[i >> 2], new double[] {.7, .86, 1, .53}[i & 3]);
            for (int i = 0; i < 4; i++) palette[12 << 2 | i] = Color.mix(0xFF000000, 0xFF9A5A2E, new double[] {.7, .86, 1, .53}[i]);
            Painted out = new Painted(Scratch.folder().resolve("painted.bin"), palette);
            for (int cz = -190; cz < -100; cz++) for (int cx = -96; cx < 26; cx++) {
                if (Math.hypot((cx + 40) / 1.5, cz + 145) + 6 * Math.sin(cx * .4) > 42) continue;
                byte[] colors = new byte[256], depths = new byte[256];
                short[] tops = new short[256];
                for (int i = 0; i < 256; i++) {
                    double x = cx * 16 + (i & 15), z = cz * 16 + (i >> 4), high = 20 * Math.sin(x * .011) + 16 * Math.cos(z * .013 + x * .004) + 5 * Math.sin(x * .07 + z * .05);
                    tops[i] = (short) (high < -14 ? 50 : 64 + high);
                    colors[i] = (byte) (high < -14 ? 12 : high < -11 ? 5 : high < 16 ? 1 : high < 28 ? 4 : 3);
                    depths[i] = (byte) (high < -14 ? Math.min(12, -14 - high) : 0);
                }
                out.paint(cx, cz, colors, tops, depths);
            }
            return out;
        } catch (IOException failed) {
            throw new UncheckedIOException(failed);
        }
    }

    public static Catalogue everywhere() {
        return Catalogue.parse(Map.of("markers", json(markers(new Random(3))), "world-events", json(List.of(Map.of("name", "Storm", "location", List.of(Map.of("event", Map.of("x", 5, "y", 70, "z", -900)))))),
            "gathering-nodes", json(List.of(Map.of("resource", "oak", "x", 9, "y", 64, "z", -800)))));
    }

    public static Owners owners() {
        List<Owners.Guild> guilds = List.of(new Owners.Guild("a", "Flint Lodge", "FL", 0xE0483E), new Owners.Guild("b", "Tidewater", "Tide", 0x1A1A66), new Owners.Guild("c", "Oak and Ember", "OAK", 0xF2C230), new Owners.Guild("d", "Snowmelt", "SNOW", 0xFFFFFF));
        Map<String, Owners.Hold> holds = new LinkedHashMap<>();
        for (int i = 0; i < 80; i++) if (i % 13 != 5) holds.put(FIRST[i % 12] + " " + (i + 1), new Owners.Hold(i % 10 < 4 ? i < 40 ? 0 : 1 : i % 10 < 7 ? 2 : i < 50 ? 3 : 0, 0, i % 17 == 1));
        return new Owners(guilds, holds);
    }

    public static Catalogue catalogue() {
        Random dice = new Random(11);
        List<Object> items = new ArrayList<>();
        for (int i = 0; i < 96; i++) {
            String[] sort = SORTS[i % SORTS.length];
            int level = 5 + dice.nextInt(100), element = dice.nextInt(5);
            Map<String, Object> item = new LinkedHashMap<>(), base = new LinkedHashMap<>(), stats = new LinkedHashMap<>();
            if (sort[0].equals("weapon")) {
                base.put("baseDamage", range(level * 2, level * 3));
                base.put("base" + ELEMENTS[element] + "Damage", range(level, level * 4));
                item.put("attackSpeed", "very_fast");
                item.put("powderSlots", 3);
                item.put("averageDps", level * 7);
            } else base.put("baseHealth", level * 40);
            stats.put(ELEMENTS[element].toLowerCase() + "Damage", range(6, 26));
            stats.put("walkSpeed", range(-14, -4));
            stats.put("manaRegen", range(3, 13));
            stats.put("raw" + Character.toUpperCase(SKILLS[element].charAt(0)) + SKILLS[element].substring(1), 7);
            if (i % 3 == 0) stats.put("raw1stSpellCost", range(-6, -1));
            item.put("displayName", FIRST[i % 12] + LAST[i / 12 % 8]);
            item.put("type", sort[0]);
            item.put("subType", sort[1]);
            item.put("tier", TIERS[i % 7]);
            item.put("requirements", Map.of("level", level, SKILLS[element], 20 + dice.nextInt(60)));
            if (i == 91) item.put("displayName", "Larchspark of the Seventeen Quiet Lanterns");
            item.put("base", base);
            item.put("identifications", stats);
            item.put("icon", Map.of("format", "attribute", "value", Map.of("id", "minecraft:" + sort[2])));
            item.put("lore", "Found under the third step of a stair that nobody remembers building.");
            items.add(item);
        }
        List<Object> recipes = new ArrayList<>();
        String[][] parts = {{"Oak Plank", "Refined Oak Wood", "stick"}, {"Iron Bar", "Refined Iron Ore", "iron_ingot"}, {"Reed String", "Refined Reed Straw", "string"}};
        for (String[] part : parts) items.add(Map.of("displayName", part[0], "internalName", part[1], "type", "material", "subType", "woodcutting", "requirements", Map.of("level", 10), "icon", Map.of("format", "attribute", "value", Map.of("id", "minecraft:" + part[2]))));
        for (int i = 0; i < 6; i++) recipes.add(Map.of("type", i % 2 == 0 ? "boots" : "bow", "skill", "tailoring", "level", range(10 + i * 4, 12 + i * 4), "materials", List.of(Map.of("item", parts[i % 3][1], "amount", 4 + i), Map.of("item", parts[(i + 1) % 3][1], "amount", 8 + i))));
        Map<String, Object> lands = new LinkedHashMap<>();
        for (int i = 0; i < 80; i++) {
            int x = -1500 + i % 10 * 190 + dice.nextInt(40), z = -3000 + i / 10 * 170 + dice.nextInt(40);
            lands.put(FIRST[i % 12] + " " + (i + 1), Map.of("location", Map.of("start", List.of(x, z), "end", List.of(x + 120 + dice.nextInt(50), z + 100 + dice.nextInt(50))), "links", i % 10 < 9 ? List.of(FIRST[(i + 1) % 12] + " " + (i + 2)) : List.of()));
        }
        return Catalogue.parse(Map.of("items", json(items), "recipes", json(recipes), "territories", json(lands), "markers", json(markers(dice))));
    }
}
