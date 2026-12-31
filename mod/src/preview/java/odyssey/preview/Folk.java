package odyssey.preview;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import odyssey.chat.Lines;
import odyssey.home.Door;
import odyssey.net.Asks;
import odyssey.net.Lists;
import odyssey.net.Model;
import odyssey.net.Model.Access;
import odyssey.net.Model.Account;
import odyssey.net.Model.Card;
import odyssey.net.Model.Me;
import odyssey.net.Model.Person;
import odyssey.net.Model.Role;
import odyssey.net.Standing;
import odyssey.net.Wire;
import odyssey.shop.Faces;
import odyssey.shop.Looks;
import odyssey.ui.Thing;

public final class Folk {
    private static final String[] NAMES = {"Brindle", "Ostrea", "Marrow", "Corvane", "Fenn", "Quill", "Alder", "Pell", "Hesper", "Wrenna", "Ludo", "Isolde", "Garrick", "Sabine", "Thessaly", "Bram", "Odalys", "Finch", "Junia", "Kestrel"},
        ENDS = {"", "wick", "haven", "field", "dene", "_II", "moor", "more"};
    private static final Role[] ROLES = {new Role("Warden", List.of(15774258)), new Role("Scout", List.of(5223514)), new Role("Keeper of the northern lanterns", List.of(15035304)), null};
    private static final String[][] LOOKS = {{}, {"name", "name-dawn"}, {}, {"frame", "frame-ring"}, {"accent", "accent-dusk"}, {}, {"name", "name-lake", "title", "title-night"}};
    public static final String ME = "900000000000000101";
    public static final Faces FACES = new Faces() {
        @Override
        public int slot(String account) { return account.hashCode() % 9 == 0 ? -1 : (account.hashCode() >>> 3) % 64; }

        @Override
        public int version() { return 1; }
    };

    public static int opened, joined;
    public static Standing standing;
    public static String since;
    private static String ended;
    public static final Door DOOR = new Door() {
        private final Account player = new Account(uuid(1), "Tansy", true, null);

        private Now now = new Now(Standing.CONNECTED, Model.current(), null, null);

        @Override
        public Now now() {
            Access access = Model.current().access();
            Standing real = standing != null ? standing : access == null ? Standing.CONNECTING : access.admitted() ? Standing.CONNECTED : "unlinked".equals(access.state()) ? Standing.NOT_LINKED : Standing.NOT_INVITED;
            return now = now.next(real, Model.current(), since, ended);
        }

        @Override
        public void join() { joined++; }

        @Override
        public Account player() { return player; }

        @Override
        public boolean invited() { return Lines.discord(Model.current().access()) != null; }

        @Override
        public void open() { opened++; }
    };

    private Folk() {}

    public static void outside(String state, String link, String notice) { outside(state, notice == null ? null : ME, link, notice); }

    public static void outside(String state, String person, String link, String notice) {
        Model.reset();
        Model.accept(new Access(state, person, null, null, null, null, link));
        ended = notice;
        standing = null;
        since = null;
    }

    private static String uuid(int i) { return "00000000-0000-4000-8000-%012x".formatted(i); }

    public static void nowhere(Standing where) {
        Model.reset();
        ended = null;
        standing = where;
    }

    public static void before(Standing where, Runnable then) {
        then.run();
        var people = Model.current().people().values().stream().map(p -> new Person(p.id(), p.name(), p.accounts().stream().map(a -> new Account(a.uuid(), a.name(), a.main(), null)).toList(), p.role(), p.level(), p.look(), p.guest())).toList();
        Model.accept(new Model.People(true, people, null));
        standing = where;
        since = "As of 10:31";
    }

    public static void gather(int online, int away) {
        shop();
        Model.reset();
        standing = null;
        since = ended = null;
        List<Account> mine = List.of(new Account(uuid(1), "Tansy", true, null), new Account(uuid(2), "TansyMines", false, null), new Account(uuid(4), "Tansy_Alt", false, null));
        Model.accept(new Access("member", ME, mine, true, null, null, null));
        List<Person> all = new ArrayList<>();
        all.add(new Person(ME, "Tansy", List.of(new Account(uuid(1), "Tansy", true, "EU7"), mine.get(1), mine.get(2)), ROLES[0], 21, Map.of("name", "name-dawn"), false));
        Random dice = new Random(5);
        for (int i = 0; i < online + away; i++) {
            String name = i == 3 ? "Bartholomew of the Seventeen Quiet Lanterns" : NAMES[i % NAMES.length] + ENDS[i / NAMES.length % ENDS.length];
            Map<String, String> look = new HashMap<>();
            String[] worn = LOOKS[i % LOOKS.length];
            for (int k = 0; k < worn.length; k += 2) look.put(worn[k], worn[k + 1]);
            String world = i >= online ? null : dice.nextInt(4) == 0 ? "EU7" : "NA" + (1 + dice.nextInt(1 + online / 6));
            List<Account> accounts = new ArrayList<>(List.of(new Account(uuid(100 + i * 3), name.length() > 16 ? "Bartholomew_1702" : name, null, world)));
            for (int k = 0; k < (i == 3 ? 5 : i % 3); k++) accounts.add(new Account(uuid(101 + i * 3 + k), "Spare" + i + "_" + k, null, null));
            all.add(new Person("9000000000000002" + (10 + i), name, accounts, i % 7 == 5 ? null : ROLES[i % 4], 1 + dice.nextInt(48), look, i % 7 == 5));
        }
        Model.accept(new Model.People(true, all, null));
        me(540L, List.of(new Card("d41", "raid", "Guild raids · 2", 1, 2, null), new Card("d42", "guild", "Guild XP · 950M", 3, 10, null), new Card("d43", "cave", "Cave · 1", 1, 1, true)), Map.of("name", "name-dawn"));
    }

    public static void me(Long coins, List<Card> cards, Map<String, String> look) { Model.accept(new Me(21, 42350L, 42000L, 46200L, coins, 20, 0, cards, look)); }

    public static void without(boolean levels, boolean coins, boolean cards, boolean looks) {
        gather(40, 3);
        Me me = Model.current().me();
        List<Person> all = Model.current().people().values().stream().map(p -> new Person(p.id(), p.name(), p.accounts(), p.role(), levels ? p.level() : null, looks ? p.look() : Map.of(), p.guest())).toList();
        Model.accept(new Model.People(true, all, null));
        Model.accept(new Me(levels ? me.level() : null, levels ? me.xp() : null, levels ? me.from() : null, levels ? me.to() : null, coins ? me.coins() : null, coins ? me.pay() : null, cards ? me.waiting() : null, cards ? me.cards() : null, looks ? me.look() : Map.of()));
        if (!looks) Looks.show(new Lists.Shop(null, 1, List.of(), List.of()));
    }

    public static void bare() {
        gather(12, 3);
        Model.accept(new Model.People(true, Model.current().people().values().stream().map(p -> new Person(p.id(), p.name(), p.accounts(), p.role(), null, Map.of(), p.guest())).toList(), null));
        Model.accept(new Me(null, null, null, null, null, null, null, null, Map.of()));
    }

    public static void elsewhere() {
        gather(40, 6);
        Person me = Model.current().self();
        Model.accept(new Model.People(null, List.of(new Person(ME, me.name(), me.accounts().stream().map(a -> new Account(a.uuid(), a.name(), a.main(), null)).toList(), me.role(), 21, me.look(), false)), null));
    }

    public static void visitor(boolean levels) { visitor(levels, 12); }

    public static void visitor(boolean levels, int online) {
        gather(online, 4);
        Me me = Model.current().me();
        List<Person> all = Model.current().people().values().stream().map(p -> new Person(p.id(), p.name(), p.accounts().stream().map(a -> new Account(a.uuid(), a.name(), a.main(), null, a.world() != null)).toList(), p.id().equals(ME) ? null : p.role(), levels ? p.level() : null, levels ? p.look() : Map.of(), p.id().equals(ME) || p.guest())).toList();
        Model.accept(new Access("guest", ME, List.of(new Account(uuid(1), "Tansy", true, null)), true, null, null, null));
        Model.accept(new Model.People(true, all, null));
        Model.accept(new Me(levels ? 1 : null, levels ? Long.valueOf(40) : null, levels ? Long.valueOf(0) : null, levels ? Long.valueOf(200) : null, levels ? Long.valueOf(20) : null, levels ? me.pay() : null, levels ? me.waiting() : null, levels ? me.cards() : null, Map.of()));
        if (!levels) Looks.show(new Lists.Shop(null, 1, List.of(), List.of()));
    }

    public static void leak() { visit(false); }
    public static void shared() { visit(true); }

    private static void visit(boolean chat) {
        gather(12, 0);
        List<Person> all = List.copyOf(Model.current().people().values());
        Model.accept(new Access("guest", ME, List.of(new Account(uuid(1), "Tansy", true, null)), chat, null, "2027-01-03T18:00:00Z", null));
        Model.accept(new Model.People(true, all, null));
    }

    public static void guest() {
        gather(0, 9);
        List<Person> all = new ArrayList<>();
        for (Person person : Model.current().people().values()) all.add(new Person(person.id(), person.name(), person.accounts().stream().map(a -> new Account(a.uuid(), a.name(), a.main(), null)).toList(), person.role(), person.level(), person.look(), person.guest() || person.id().equals(ME)));
        Model.accept(new Access("guest", ME, List.of(new Account(uuid(1), "Tansy", true, null)), false, null, "2027-01-03T18:00:00Z", null));
        Model.accept(new Model.People(true, all, null));
        Model.accept(new Me(2, 260L, 200L, 600L, null, 0, 0, List.of(new Card("d51", "chat", "Say hello", 0, 1, null)), Map.of()));
    }

    private static Lists.Look look(String id, String kind, String text, Integer price, boolean owned, List<Integer> colors, String art, String words) {
        return new Lists.Look(id, kind, text, price, owned, new Lists.Style(colors, art, words, null, null, null, null), 1, null, null, false);
    }

    public static void shop() {
        Looks.show(new Lists.Shop(540L, 1, List.of(), List.of(look("name-dawn", "name", "Dawn", 600, true, List.of(16757575, 16740207), null, null), look("frame-ring", "frame", "Ring", 400, false, null, "ring", null),
            look("name-pine", "name", "Pine", 150, true, List.of(6930596), null, null), look("name-lake", "name", "Lake", 1500, false, List.of(6860031), null, null),
            look("accent-copper", "accent", "Copper", 300, false, List.of(14850141), null, null), look("title-early", "title", "Early bird", 250, false, null, null, "Early bird"),
            look("accent-dusk", "accent", "Dusk", 300, false, List.of(9602022, 16485309), null, null), look("title-night", "title", "Night owl", 250, false, null, null, "Night owl"),
            look("title-gone", "title", "Gone", null, false, null, null, "Gone"), look("greeting-hello", "greeting", "Hello", 90, false, null, null, "Ahoy"), look("frame-later", "frame", "Later", 90, false, null, "comet", null))));
    }

    public static final class Desk implements Asks {
        public final List<Wire.Action> asked = new ArrayList<>();
        public final List<Consumer<String>> answers = new ArrayList<>();

        @Override
        public void ask(Wire.Action action, Consumer<String> answer) {
            asked.add(action);
            answers.add(answer);
        }

        public void answer(String refusal) { answers.removeFirst().accept(refusal); }
    }

    static BufferedImage faces() {
        BufferedImage out = new BufferedImage(Thing.WIDE, Thing.TALL, BufferedImage.TYPE_INT_ARGB);
        int[] things = new int[Thing.WIDE * Thing.TALL];
        Thing.draw(things);
        out.setRGB(0, 0, Thing.WIDE, Thing.TALL, things, 0, Thing.WIDE);
        Random dice = new Random(3);
        for (int slot = 0; slot < 256; slot++) {
            int left = slot % 16 * 8, top = slot / 16 * 8, skin = 0xFF000000 | 150 + dice.nextInt(90) << 16 | 110 + dice.nextInt(70) << 8 | 80 + dice.nextInt(60), hair = 0xFF000000 | dice.nextInt(0x707070), eye = 0xFF000000 | dice.nextInt(0xA0C0FF);
            for (int i = 0; i < 64; i++) {
                int x = i % 8, y = i / 8, color = y < 2 || y < 5 && (x == 0 || x == 7) ? hair : y == 4 && (x == 1 || x == 6) ? 0xFFFFFFFF : y == 4 && (x == 2 || x == 5) ? eye : y == 6 && x > 2 && x < 5 ? 0xFF8A4A40 : skin;
                out.setRGB(left + x, top + y, color);
            }
        }
        return out;
    }

    static BufferedImage picture() {
        BufferedImage out = new BufferedImage(640, 400, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 400; y++) for (int x = 0; x < 640; x++) {
            double hill = 250 + 40 * Math.sin(x / 70.0), sun = Math.hypot(x - 430, y - 130);
            out.setRGB(x, y, y > hill ? 0xFF16284A : sun < 46 ? 0xFFFFD78F : 0xFF000000 | 70 + y / 4 << 16 | 100 + y / 4 << 8 | 190 - y / 6);
        }
        return out;
    }
}
