package odyssey;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Tooltip;
import odyssey.lookup.Tooltip.Cell;
import odyssey.lookup.Tooltip.Line;
import odyssey.lookup.Tooltip.Part;
import org.junit.jupiter.api.Test;

final class TooltipTest {
    private static final String BOW = """
        [{"displayName":"Lantern Bow","internalName":"Old Lantern Bow","type":"weapon","subType":"bow","tier":"mythic","emblem":"diamond_6","elements":["thunder","air"],"attackSpeed":"superSlow","averageDps":1877,"restriction":"untradable","powderSlots":3,
        "requirements":{"level":100,"classRequirement":"archer","dexterity":70},"majorIds":{"Lamplight":"Arrows glow"},
        "identifications":{"raw1stSpellCost":{"min":-6,"max":-1},"walkSpeed":{"min":-26,"max":-14},"manaSteal":{"min":4,"max":8},"rawStrength":5,"spellDamage":{"min":15,"max":65}},
        "base":{"baseDamage":{"min":520,"max":660},"baseAirDamage":{"min":530,"max":600}}}]""";

    private static Catalogue one(String json) { return Catalogue.parse(Map.of("items", json.getBytes(StandardCharsets.UTF_8))); }
    private static String plain(List<Cell> cells) { return cells.stream().flatMap(cell -> cell.parts().stream()).filter(part -> part.font().equals("language/wynncraft") || part.font().startsWith("offset")).map(Part::text).collect(Collectors.joining()); }
    private static List<String> read(List<Line> lines) { return lines.stream().map(line -> plain(line.left()) + (line.right().isEmpty() ? "" : " | " + plain(line.right()))).toList(); }

    @Test
    void itReadsLikeTheItemInAChest() {
        List<String> lines = read(Tooltip.of(one(BOW), 0, 80));
        assertEquals("Lantern Bow", lines.get(1));
        List<String> wanted = List.of("1,877 DPS", " Super Slow (0.51 hits/s)", " 520-660  530-600", "Class Type | Archer", "Combat Level | 100", "Strength | +5", "Mana Steal | +4/3s to +8/3s", "Walk Speed | -26% to -14%", "Spell Damage | +15% to +65%", "Arrow Storm Cost | -1 to -6", "Lamplight: Arrows glow");
        int at = -1;
        for (String line : wanted) {
            int found = lines.indexOf(line);
            assertTrue(found > at, "\"" + line + "\" comes in its place in " + lines);
            at = found;
        }
        assertTrue(lines.stream().noneMatch(line -> line.contains("Powder") || line.contains("null")));
    }

    @Test
    void anIngredientStartsWithWhatItCosts() {
        List<String> lines = read(Tooltip.of(one("[{\"displayName\":\"Reed\",\"type\":\"ingredient\",\"tier\":\"TIER_1\",\"requirements\":{\"level\":117,\"skills\":[\"jeweling\"]},\"identifications\":{\"rawStrength\":{\"min\":1,\"max\":2}},\"itemOnlyIDs\":{\"durabilityModifier\":-135000,\"strengthRequirement\":18},\"consumableOnlyIDs\":{\"duration\":-30,\"charges\":0}}]"), 0, 80));
        int at = lines.indexOf("Durability | -135");
        assertTrue(at > 0, lines.toString());
        assertEquals(List.of("Min. Strength | +18", "Duration | -30s", "", "Strength | +1 to +2"), lines.subList(at + 1, at + 5));
    }

    @Test
    void aCharmShowsWhatItTakesToo() {
        List<Line> all = Tooltip.of(one("[{\"displayName\":\"Charm of Reeds\",\"type\":\"charm\",\"tier\":\"fabled\",\"requirements\":{\"level\":105},\"identifications\":{\"gatheringExperience\":{\"min\":14,\"max\":21}},\"base\":{\"damageFromMobs\":{\"min\":4,\"max\":16}}}]"), 0, 80);
        List<String> lines = read(all);
        assertTrue(lines.contains("Gathering Experience | +14% to +21%") && lines.contains("Damage taken from mobs | +4% to +16%"), lines.toString());
        assertEquals(0xFAACAC, all.get(lines.indexOf("Damage taken from mobs | +4% to +16%")).right().getFirst().parts().getFirst().color(), "and that is not good");
    }

    @Test
    void aToolShowsItsSpeedAndHowLongItLasts() {
        List<String> lines = read(Tooltip.of(one("[{\"displayName\":\"Reed Scythe\",\"type\":\"tool\",\"subType\":\"scythe\",\"tier\":\"fabled\",\"gatheringSpeed\":400,\"durability\":350,\"requirements\":{\"level\":115}}]"), 0, 80));
        int at = lines.indexOf("400 Gathering Speed");
        assertTrue(at > 0 && lines.get(at + 1).equals("Durability 350") && lines.indexOf("Gathering Level | 115") > at, lines.toString());
    }

    @Test
    void anItemWithBrokenDataShowsItsNameAndTheOthersStayWhole() {
        String whole = BOW.strip().substring(1, BOW.strip().length() - 1);
        for (String[] change : new String[][] {{"\"averageDps\":1877", "\"averageDps\":\"lots\""}, {"\"level\":100", "\"level\":\"soon\""}, {"diamond_6", "diamond_x"}}) {
            assertTrue(whole.contains(change[0]));
            Catalogue all = one("[" + whole.replace(change[0], change[1]).replace("Lantern Bow", "Broken Bow") + "," + whole + "]");
            assertEquals(2, all.size(), change[1]);
            List<RuntimeException> broken = new ArrayList<>();
            for (int id = 0; id < 2; id++) {
                List<Line> lines = Tooltip.of(all, id, 80, broken::add);
                boolean bad = all.name(id).equals("Broken Bow");
                assertEquals(bad ? List.of("Broken Bow") : read(Tooltip.of(one(BOW), 0, 80)), read(lines), change[1]);
                if (bad) assertEquals(0xAA00AA, lines.getFirst().left().getFirst().parts().getFirst().color());
            }
            assertEquals(1, broken.size(), change[1]);
        }
        List<String> without = read(Tooltip.of(one(BOW.replace("\"level\":100", "\"level\":null")), 0, 80));
        assertTrue(without.contains("1,877 DPS") && without.stream().noneMatch(line -> line.startsWith("Combat Level")), without.toString());
    }

    @Test
    void theLevelIsMetOrNot() {
        for (int level : new int[] {0, 80, 100}) {
            Line line = Tooltip.of(one(BOW), 0, level).stream().filter(one -> plain(one.left()).equals("Combat Level")).findFirst().orElseThrow();
            assertEquals(level == 0 ? 0xE005 : level == 100 ? 0xE006 : 0xE007, line.left().getFirst().parts().getFirst().text().codePointAt(0));
        }
    }

    @Test
    void itsFrameHasTheColourOfTheRarity() {
        assertEquals("mythic", Tooltip.style(one(BOW), 0));
        assertEquals("", Tooltip.style(one("[{\"displayName\":\"Reed\",\"type\":\"ingredient\",\"tier\":\"TIER_2\",\"requirements\":{\"level\":4,\"skills\":[\"cooking\"]}}]"), 0));
    }

    @Test
    void everyKindOfEntryHasOne() {
        Catalogue all = odyssey.preview.Invented.catalogue();
        for (int id = 0; id < all.size(); id++) {
            List<Line> lines = Tooltip.of(all, id, 50);
            assertTrue(lines.size() > 2, all.name(id));
            assertEquals(all.name(id), plain(lines.get(1).left()));
        }
    }
}
