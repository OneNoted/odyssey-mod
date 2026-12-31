package odyssey.lookup;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import odyssey.lookup.Catalogue.Details;
import odyssey.lookup.Catalogue.Kind;
import odyssey.lookup.Catalogue.Stat;
import odyssey.lookup.Catalogue.Tier;

public final class Tooltip {
    public record Part(String text, String font, int color, boolean shadow, int back) {}
    public record Cell(List<Part> parts, int wide, boolean middle) {}
    public record Line(List<Cell> left, List<Cell> right, boolean centre, int wrap) {}

    public static final int ON = Integer.MIN_VALUE;
    private static final String SPACE = "space", TEXT = "language/wynncraft", SPRITE = "tooltip/attribute/sprite", NEED = "tooltip/requirement/sprite";
    private static final int WHITE = 0xFFFFFF, GRAY = 0xAAAAAA, DARK = 0x555555, GOOD = 0xACFAC6, GOOD_DARK = 0x6D9E7E, POOR = 0xFAACAC, POOR_DARK = 0xA87474, FORBID = 0xFF4242, TABLE = 150;
    private static final List<String> SKILLS = List.of("Strength", "Dexterity", "Intelligence", "Defence", "Agility"), ELEMENTS = List.of("Earth", "Thunder", "Water", "Fire", "Air"),
        SPRITES = List.of("helmet", "chestplate", "leggings", "boots", "bow", "dagger", "wand", "relik", "spear", "axe", "scythe", "pickaxe", "rod", "ring", "bracelet", "necklace", "material", "trinket", "crafted", "normal", "unique", "rare", "legendary", "fabled", "mythic", "potion", "tome", "aspect", "charm", "scroll", "food", "ingredient"),
        FRAMES = List.of("diamond", "square", "hexagon", "shield", "badge", "sticker"), DAMAGES = List.of("", "neutral ", "fire ", "water ", "air ", "thunder ", "earth ", "elemental ");
    private static final List<String> ORDER = order();
    private static final Map<String, List<String>> SPELLS = Map.of("Mage", List.of("Heal", "Teleport", "Meteor", "Ice Snake"), "Archer", List.of("Arrow Storm", "Escape", "Arrow Bomb", "Arrow Shield"),
        "Warrior", List.of("Bash", "Charge", "Uppercut", "War Scream"), "Assassin", List.of("Spin Attack", "Dash", "Multihit", "Smoke Bomb"), "Shaman", List.of("Totem", "Haul", "Aura", "Uproot"));
    private static final Map<String, String> SPEEDS = Map.of("super fast", "4.3", "very fast", "3.1", "fast", "2.5", "normal", "2.05", "slow", "1.5", "very slow", "0.83", "super slow", "0.51");
    private final List<Line> out = new ArrayList<>();
    private final Catalogue all;
    private final Details details;
    private final int id, level;
    private final Look look;

    private record Look(int name, int tag, int line, int frame) {}

    private Tooltip(Catalogue all, int id, int level) {
        this.all = all;
        this.id = id;
        this.level = level;
        details = all.details(id);
        look = switch (all.kind(id)) {
            case INGREDIENT -> new Look(0x20AA20, 0x7DC97D, 0x7DC97D, 7);
            case MATERIAL -> new Look(0x3CB0E6, 0x90C5DE, 0x90C5DE, 7);
            default -> switch (all.tier(id)) {
                case UNIQUE -> new Look(0xFFFF55, 0xFFF2B3, 0xFFF2B3, 1);
                case RARE -> new Look(0xFF55FF, 0xF2C2F2, 0xF2C2F2, 2);
                case LEGENDARY -> new Look(0x55FFFF, 0xCFF9F9, 0xC2F2F2, 3);
                case FABLED -> new Look(0xFF5555, 0xF2C2C2, 0xF2C2C2, 4);
                case MYTHIC -> new Look(0xAA00AA, 0xE0B3E6, 0xE0B3E6, 5);
                case SET -> new Look(0x55FF55, 0xAED4D4, 0xAED4D4, 7);
                default -> new Look(WHITE, 0xE0E0E0, 0xE0E0E0, 0);
            };
        };
    }

    public static List<Line> of(Catalogue all, int id, int level) {
        Tooltip one = new Tooltip(all, id, level);
        one.head();
        one.base();
        one.needs();
        one.stats();
        one.rest();
        one.blank();
        return List.copyOf(one.out);
    }

    public static List<Line> of(Catalogue all, int id, int level, Consumer<RuntimeException> broken) {
        try {
            return of(all, id, level);
        } catch (RuntimeException changed) {
            broken.accept(changed);
            return name(all, id);
        }
    }

    public static List<Line> name(Catalogue all, int id) { return List.of(new Line(List.of(cell(text(all.name(id), new Tooltip(all, id, 0).look.name))), List.of(), false, 0)); }

    public static String style(Catalogue all, int id) {
        return switch (all.kind(id)) {
            case WEAPON, ARMOUR, ACCESSORY, TOME, CHARM, TOOL -> all.tier(id) == Tier.NONE || all.tier(id) == Tier.SET ? "" : all.tier(id).name().toLowerCase(Locale.ROOT);
            default -> "";
        };
    }

    private static List<String> order() {
        List<String> out = new ArrayList<>(SKILLS.stream().map(skill -> skill.toLowerCase(Locale.ROOT)).toList());
        out.add("");
        out.addAll(List.of("knockback", "health regen%", "mana regen", "life steal", "mana steal", "combat experience%", "loot bonus%", "reflection%", "thorns%", "exploding%", "walk speed%", "attack speed", "poison", "health", "stealing%", "health regen",
            "max mana", "healing efficiency%", "slow enemy%", "weaken enemy%", "main attack range%"));
        out.add("");
        for (String attack : List.of("", "spell ", "main attack ")) for (String damage : DAMAGES) for (String unit : List.of("%", "")) out.add(damage + attack + "damage" + unit);
        out.add("critical damage bonus%");
        out.add("");
        for (String element : ELEMENTS) out.add(element.toLowerCase(Locale.ROOT) + " defence%");
        out.add("elemental defence%");
        out.add("");
        out.addAll(List.of("sprint%", "sprint regen%", ""));
        for (String spell : List.of("1st", "2nd", "3rd", "4th")) for (String unit : List.of("", "%")) out.add(spell + " spell cost" + unit);
        out.addAll(List.of("", "jump height", "gathering experience%", "loot quality%"));
        return List.copyOf(out);
    }

    private static Part part(String text, String font, int color) { return new Part(text, font, color, font.equals(TEXT), ON); }
    private static Part text(String text, int color) { return part(text, TEXT, color); }
    private static Part move(int by) { return part(Character.toString(0xD0000 + by), SPACE, WHITE); }
    private static Cell cell(Part... parts) { return new Cell(List.of(parts), 0, false); }
    private static String letter(int code) { return Character.toString(code); }
    private static String signed(int value) { return "%+,d".formatted(value); }

    private void add(List<Cell> left, List<Cell> right) { out.add(new Line(left, right, false, 0)); }
    private void left(Cell... cells) { add(List.of(cells), List.of()); }
    private void centre(Cell... cells) { out.add(new Line(List.of(cells), List.of(), true, 0)); }
    private void wrap(boolean centre, Part... parts) { out.add(new Line(List.of(cell(parts)), List.of(), centre, 1)); }
    private void blank() { left(); }
    private void line() { centre(cell(part(letter(0xE000), "tooltip/divider", look.line))); }

    private static List<Part> tag(String text, int color) {
        StringBuilder below = new StringBuilder(letter(0xE060)).append(letter(0xCFFFF)), above = new StringBuilder();
        for (char c : text.toLowerCase(Locale.ROOT).toCharArray()) {
            int code = c >= 'a' && c <= 'z' ? c - 'a' : c >= '0' && c <= '9' ? 32 + c - '0' : -1;
            below.append(code < 0 ? letter(0xE061) : letter(0xE030 + code)).append(letter(0xCFFFF));
            above.append(code < 0 ? " " : letter(0xE000 + code));
        }
        return List.of(new Part(below.append(letter(0xE062)).toString(), "banner/box", color, false, 2), new Part(above.toString(), "banner/box", 0, false, ON));
    }

    private static List<Part> stars(int count) {
        List<Part> parts = new ArrayList<>();
        parts.add(new Part(letter(0xE060) + letter(0xCFFFF) + (letter(0xE001) + letter(0xCFFFF)).repeat(3) + letter(0xE062), "banner/symbol", DARK, false, 2));
        if (count > 0) parts.add(new Part(letter(0xE000).repeat(count), "banner/symbol", List.of(0xFFFF55, 0xFF55FF, 0x55FFFF).get(count - 1), false, ON));
        if (count < 3) parts.add(new Part(letter(0xE000).repeat(3 - count), "banner/symbol", 0, false, ON));
        return parts;
    }

    private static List<Part> badge(int code, int color) { return List.of(new Part(letter(0xE000 + code), "tooltip/banner", color, false, 0), new Part(letter(0xF000 + code), "tooltip/banner", WHITE, false, ON)); }

    private void head() {
        blank();
        Kind kind = all.kind(id);
        String sub = all.sub(id).toLowerCase(Locale.ROOT), type = kind == Kind.TOME ? "tome" : kind == Kind.WEAPON || kind == Kind.ARMOUR || kind == Kind.ACCESSORY || kind == Kind.TOOL ? sub : kind.name().toLowerCase(Locale.ROOT);
        String[] emblem = all.emblem(id).split(" ");
        List<String> elements = new ArrayList<>(List.of(emblem).subList(1, emblem.length));
        List<Part> third = new ArrayList<>();
        if (!details.set().isEmpty()) {
            third.addAll(tag(details.set().endsWith(" Set") ? details.set() : details.set() + " set", look.tag));
            third.add(move(3));
        }
        for (int i = 0; i < elements.size(); i++) {
            third.addAll(badge(6 + element(elements.get(i)), look.tag));
            third.add(move(i < elements.size() - 1 || elements.size() == 1 ? -1 : 0));
        }
        if (elements.size() == 1) third.addAll(tag(elements.getFirst(), look.tag));
        List<Part> name = new ArrayList<>();
        int sprite = SPRITES.indexOf(type), from = third.isEmpty() ? 0xE000 : 0xF000;
        String[] shape = (emblem[0].isEmpty() ? kind == Kind.INGREDIENT || kind == Kind.MATERIAL ? "square_4" : "" : emblem[0]).split("_");
        int variant = kind == Kind.INGREDIENT || kind == Kind.MATERIAL ? 4 : shape.length > 1 ? Integer.parseInt(shape[1]) : 1;
        boolean framed = sprite >= 0 && FRAMES.contains(shape[0]);
        if (framed) {
            name.add(move(-16));
            name.add(new Part(letter(from + (variant - 1) * 16 + FRAMES.indexOf(shape[0])), "tooltip/emblem/frame", WHITE, false, ON));
            name.add(move(-49));
            name.add(new Part(letter(from + sprite / 9 * 16 + sprite % 9), "tooltip/emblem/sprite", 0x00EB1C, false, ON));
            name.add(move(5));
        }
        name.add(text(all.name(id), look.name));
        left(new Cell(name, 0, false));
        List<Part> tags = new ArrayList<>();
        if (framed) tags.add(move(38));
        Tier tier = all.tier(id);
        if (kind == Kind.INGREDIENT) tags.addAll(stars(Math.max(0, tier.ordinal() - Tier.STAR0.ordinal())));
        else if (tier != Tier.NONE && tier != Tier.SET) tags.addAll(tag(tier.name(), look.name));
        if (!tags.isEmpty() && !(tags.size() == 1 && framed)) tags.add(move(3));
        tags.addAll(tag(type, look.tag));
        String bound = note("Restriction ");
        if (!bound.isEmpty()) {
            tags.add(move(3));
            tags.addAll(badge(bound.startsWith("Quest") ? 3 : 2, FORBID));
        }
        left(new Cell(tags, 0, false));
        if (third.isEmpty()) return;
        if (framed) third.addFirst(move(38));
        left(new Cell(third, 0, false));
    }

    private static int element(String name) {
        for (int i = 0; i < ELEMENTS.size(); i++) if (ELEMENTS.get(i).equalsIgnoreCase(name)) return i;
        return 0;
    }

    private String note(String start) { return details.notes().stream().filter(note -> note.startsWith(start)).map(note -> note.substring(start.length())).findFirst().orElse(""); }

    private void large(String value, String about) { left(cell(part(value, "offset/wynncraft_quad/12", look.line), text(" " + about, WHITE))); }

    private static List<Part> sprite(int element) {
        String letter = letter(0xE000 + element);
        return List.of(new Part(switch (element) {
            case 0 -> letter(0xCFFFF) + letter + letter(0xCFFFF);
            case 1, 4 -> letter + letter(0xCFFFF);
            default -> letter;
        }, SPRITE, WHITE, false, ON));
    }

    private void base() {
        if (all.kind(id) == Kind.WEAPON) {
            blank();
            String dps = note("Average dps "), speed = note("Attack speed ");
            if (!dps.isEmpty()) large("%,d".formatted(Integer.parseInt(dps)), "DPS");
            if (!speed.isEmpty()) left(cell(part(letter(0xE007), SPRITE, WHITE), text(" " + title(speed), GRAY), text(" (" + SPEEDS.getOrDefault(speed.toLowerCase(Locale.ROOT), "?") + " hits/s)", DARK)));
            grid(" damage", "Damage", false);
        } else if (all.kind(id) == Kind.ARMOUR || all.kind(id) == Kind.ACCESSORY) {
            blank();
            details.base().stream().filter(stat -> stat.name().equals("Health")).findFirst().ifPresent(stat -> large(signed(stat.max()), "Health"));
            if (details.base().stream().noneMatch(stat -> stat.name().endsWith(" defence"))) return;
            left(cell(text("Elemental Defences", GRAY)));
            grid(" defence", "", true);
        } else if (all.kind(id) == Kind.TOOL) {
            String speed = note("Gathering speed "), lasts = note("Durability ");
            if (!speed.isEmpty() || !lasts.isEmpty()) blank();
            if (!speed.isEmpty()) large(speed, "Gathering Speed");
            if (!lasts.isEmpty()) left(cell(text("Durability " + lasts, GRAY)));
        } else if (all.kind(id) == Kind.INGREDIENT) {
            blank();
            large(Integer.toString(all.level(id)), "Crafting Level");
        }
    }

    private void grid(String end, String plain, boolean signed) {
        List<Cell> cells = new ArrayList<>();
        for (int i = -1; i < ELEMENTS.size(); i++) for (Stat stat : details.base()) {
            if (!stat.name().equals(i < 0 ? plain : ELEMENTS.get(i) + end)) continue;
            List<Part> parts = new ArrayList<>();
            if (cells.size() % 3 != 0) parts.add(text(" ", GRAY));
            parts.addAll(sprite(i < 0 ? 5 : i));
            parts.add(text(" " + (signed ? signed(stat.max()) : stat.min() + "-" + stat.max()), GRAY));
            cells.add(new Cell(parts, signed ? 40 : 0, false));
        }
        for (int i = 0; i < cells.size(); i += 3) left(cells.subList(i, Math.min(cells.size(), i + 3)).toArray(Cell[]::new));
    }

    private void need(String what, String value, Boolean met) {
        add(List.of(cell(new Part(letter(met == null ? 0xE005 : met ? 0xE006 : 0xE007) + letter(0xCFFFF) + " ", NEED, WHITE, false, ON), text(what, WHITE))), List.of(cell(text(value, GRAY))));
    }

    private void needs() {
        if (details.needs().isEmpty()) return;
        List<String> rest = new ArrayList<>(details.needs());
        if (all.kind(id) == Kind.INGREDIENT) {
            left(cell(move(2), text("Can be used in recipes for", GRAY)));
            rest.removeIf(need -> need.startsWith("Level "));
            wrap(false, move(2), text(String.join(", ", rest), GRAY));
            return;
        }
        line();
        int[] points = new int[SKILLS.size()];
        boolean any = false;
        for (int i = 0; i < points.length; i++) for (String need : details.needs()) if (need.matches(SKILLS.get(i) + " -?\\d+")) {
            points[i] = Integer.parseInt(need.substring(SKILLS.get(i).length() + 1));
            rest.remove(need);
            any = true;
        }
        if (any) {
            List<Cell> frames = new ArrayList<>(), values = new ArrayList<>();
            for (int i = 0; i < points.length; i++) {
                boolean none = points[i] == 0;
                frames.add(new Cell(List.of(new Part(letter(none ? 0xE007 : 0xE000 + look.frame), "tooltip/requirement/frame", WHITE, false, ON), move(-25), new Part(letter((none ? 0xE010 : 0xE000) + i), NEED, WHITE, false, ON)), 29, true));
                values.add(new Cell(List.of(new Part(letter(0xE005) + letter(0xCFFFF), NEED, WHITE, false, ON), move(3), text(Integer.toString(points[i]), none ? DARK : GRAY)), 30, true));
            }
            blank();
            out.add(new Line(frames, List.of(), true, -TABLE));
            blank();
            out.add(new Line(values, List.of(), true, -TABLE));
            blank();
        }
        String last = "";
        for (String need : rest) {
            if (need.startsWith("Level ")) last = need.substring(6);
            else if (need.startsWith("Quest ")) need("Quest", need.substring(6), null);
            else if (SPELLS.containsKey(need)) need("Class Type", need, null);
            else need(need, "", null);
        }
        if (!last.isEmpty()) need(all.kind(id) == Kind.MATERIAL || all.kind(id) == Kind.TOOL ? "Gathering Level" : "Combat Level", last, level <= 0 || all.kind(id) == Kind.MATERIAL || all.kind(id) == Kind.TOOL ? null : level >= Integer.parseInt(last));
    }

    private void stats() {
        List<Stat> left = new ArrayList<>(details.stats());
        if (all.kind(id) == Kind.CHARM || all.kind(id) == Kind.TOME) left.addAll(details.base());
        if (left.isEmpty() && details.majors().isEmpty()) return;
        line();
        if (all.kind(id) == Kind.INGREDIENT) {
            List<Stat> first = left.stream().filter(stat -> stat.name().equals("Durability modifier") || stat.name().endsWith(" requirement") || stat.name().equals("Duration") || stat.name().equals("Charges")).toList();
            for (Stat stat : first) {
                boolean lasts = stat.name().startsWith("Durability"), needs = stat.name().endsWith(" requirement");
                String name = lasts ? "Durability" : needs ? "Min. " + title(stat.name().replace(" requirement", "")) : stat.name();
                add(List.of(cell(text(name, WHITE))), List.of(cell(text(signed(lasts ? stat.min() / 1000 : stat.min()) + (stat.name().equals("Duration") ? "s" : ""), stat.good() ? GOOD : POOR))));
            }
            left.removeAll(first);
            if (!first.isEmpty() && !left.isEmpty()) blank();
        }
        boolean gap = false, some = false;
        for (String key : ORDER) {
            if (key.isEmpty()) {
                gap = some;
                continue;
            }
            for (Stat stat : List.copyOf(left)) if (key.equals(stat.name().toLowerCase(Locale.ROOT) + (stat.percent() ? "%" : ""))) {
                if (gap) blank();
                gap = false;
                some = true;
                stat(stat);
                left.remove(stat);
            }
        }
        if (some && !left.isEmpty()) blank();
        left.forEach(this::stat);
        for (String major : details.majors()) {
            if (!details.stats().isEmpty()) blank();
            String[] about = major.split(" · ", 2);
            wrap(false, part(letter(0xE000), "tooltip/identification/major", look.line), move(2), text(about[0] + (about.length > 1 ? ": " : ""), look.line), text(about.length > 1 ? about[1].replaceAll(" +", " ") : "", GRAY));
        }
    }

    private void stat(Stat stat) {
        String key = stat.name().toLowerCase(Locale.ROOT), name = title(stat.name()), unit = stat.percent() ? "%" : switch (key) {
            case "mana regen" -> "/5s";
            case "mana steal", "life steal", "poison" -> "/3s";
            case "attack speed" -> " tier";
            default -> "";
        };
        name = switch (key) {
            case "loot bonus" -> "Loot";
            case "critical damage bonus" -> "Critical Damage";
            case "damage from mobs" -> "Damage taken from mobs";
            case "leveled xp bonus" -> "XP from content";
            case "leveled loot bonus" -> "Loot from content";
            default -> name;
        };
        boolean lower = key.endsWith("spell cost") || key.endsWith(" requirement"), good = stat.good() != key.equals("damage from mobs");
        if (key.endsWith("spell cost")) for (String need : details.needs()) if (SPELLS.containsKey(need)) name = SPELLS.get(need).get(key.charAt(0) - '1') + " Cost";
        int first = lower ? stat.max() : stat.min(), last = lower ? stat.min() : stat.max(), color = good ? GOOD : POOR;
        Part value = text(signed(last) + unit, color);
        List<Part> about = new ArrayList<>();
        int skill = SKILLS.indexOf(name);
        if (skill >= 0 && (all.kind(id) == Kind.WEAPON || all.kind(id) == Kind.INGREDIENT)) about.add(new Part(List.of(letter(0xCFFFF) + letter(0xE010) + letter(0xD0002), letter(0xE011) + letter(0xD0002), letter(0xCFFFF) + letter(0xE012) + letter(0xD0002), letter(0xCFFFF) + letter(0xE013) + letter(0xD0003), letter(0xE014) + letter(0xD0002)).get(skill), SPRITE, WHITE, false, ON));
        about.add(text(name, WHITE));
        add(List.of(new Cell(about, 0, false)), List.of(first == last ? cell(value) : cell(text(signed(first) + unit, color), text(" to ", good ? GOOD_DARK : POOR_DARK), value)));
    }

    private void rest() {
        if (all.kind(id) == Kind.MATERIAL && !details.lore().isEmpty()) {
            line();
            wrap(true, text(details.lore().replace("\n", " ").replaceAll(" +", " "), GRAY));
        }
    }

    private static String title(String text) {
        StringBuilder out = new StringBuilder(text.toLowerCase(Locale.ROOT));
        for (int i = 0; i < out.length(); i++) if (i == 0 || out.charAt(i - 1) == ' ') out.setCharAt(i, Character.toUpperCase(out.charAt(i)));
        return out.toString();
    }
}
