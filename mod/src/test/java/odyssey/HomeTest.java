package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import odyssey.home.HomeView;
import odyssey.home.Memory;
import odyssey.home.People;
import odyssey.net.Lists;
import odyssey.net.Model.Access;
import odyssey.net.Model.Account;
import odyssey.net.Model.Person;
import odyssey.net.Model;
import odyssey.net.Standing;
import odyssey.preview.Folk;
import odyssey.preview.HomeScenes;
import odyssey.preview.Preview.Stage;
import odyssey.preview.Preview;
import odyssey.shop.Looks;
import odyssey.ui.Key;
import odyssey.ui.Paint;
import odyssey.ui.Type;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class HomeTest {
    private static Stage stage() { return Screen.stage(2, true); }

    private static Person person(String id, String name, String... worlds) {
        List<Account> accounts = new java.util.ArrayList<>();
        for (String world : worlds) accounts.add(new Account(id + accounts.size(), name + accounts.size(), null, world));
        return new Person(id, name, accounts, null, 1, Map.of(), false);
    }

    private static void with(Person... people) {
        Model.reset();
        Model.accept(new Access("member", "me", List.of(), true, null, null, null));
        Model.accept(new Model.People(true, List.of(people), null));
    }

    private static String names(List<People.One> all) { return all.stream().map(one -> one.person().name()).collect(Collectors.joining(" ")); }

    @Test
    void whoYouWouldPlayWithComesFirst() {
        with(person("me", "Me", "EU7"), person("1", "zoe", "EU7"), person("2", "Ada"), person("3", "Cy", "NA2"), person("4", "Bo", "NA2"), person("5", "Abe", "AS1"), person("6", "Dee", null, "EU7"));
        assertEquals("Dee zoe Bo Cy Abe Ada", names(People.around(Model.current())));
    }

    private static List<Paint.Label> labels(String scene, Type type) {
        Stage stage = new Stage(type, 1, Screen.MAIN, Screen.ACCENT, true);
        HomeScenes.play(scene, stage);
        stage.ui.frame(1, 480, 270, 1, true, true);
        return stage.ui.labels();
    }

    private static String text(String scene) { return labels(scene, Screen.letters()).stream().map(Paint.Label::text).collect(Collectors.joining("|")); }

    @Test
    void whatTheGuildSwitchedOffIsMissing() {
        String full = text("home"), bare = text("home-bare");
        assertTrue(full.contains("Level 21"));
        assertFalse(bare.matches("(?s).*Level \\d.*"), bare);
    }

    @Test
    void everyScreenOpensWithAnyPartSwitchedOff() {
        for (int off : new int[] {0, 1, 2, 4, 8, 15}) {
            Runnable data = () -> Folk.without((off & 1) == 0, (off & 2) == 0, (off & 4) == 0, (off & 8) == 0);
            Stage stage = stage();
            HomeScenes.home(stage, data);
            assertFalse(HomeView.words(Model.current()).stream().anyMatch(word -> word.contains("null")));
            stage.press("Alder");
            String person = Screen.told(stage, 2);
            assertEquals((off & 1) == 0, person.contains("Level "), person);
            assertFalse(person.contains("null"), person);
            stage.ui.type("warden");
            stage.keys(Key.DOWN, Key.ENTER, Key.ESCAPE, Key.ESCAPE);
            stage.ui.turn(stage.ui.tabs().get("Shop").get());
            stage.frame(3);
            assertEquals("Shop", stage.ui.title());
            stage.click(370, 60);
            stage.click(82, 184);
            stage.keys(Key.RIGHT, Key.DOWN, Key.ENTER);
        }
        Folk.shop();
    }

    @Test
    void aGuestNeverLearnsAWorldEvenWhenItArrives() {
        for (String[] one : new String[][] {{"home-guest", "9 people"}, {"home-guest-leak", "12 people"}, {"home-shared", "12 people"}}) {
            String guest = text(one[0]);
            assertTrue(guest.contains(one[1]) && guest.contains("Guest until 3 Jan"), guest);
            assertFalse(guest.contains("online") || guest.matches("(?s).*(EU|NA)\\d.*"), guest);
        }
        for (Paint.Label label : labels("home-shared", Screen.letters())) assertEquals(0xFF, label.color() >>> 24, label.text() + " is faded");
    }

    @Test
    void aVisitorSeesWhoIsOnlineFirstButNeverWhere() {
        String home = text("home-visitor");
        assertTrue(home.contains("12 online") && home.contains("Guest") && !home.contains("until"), home);
        assertFalse(home.matches("(?s).*(EU|NA)\\d.*"), home);
        Folk.visitor(true, 12);
        var all = odyssey.home.People.around(Model.current());
        assertEquals(16, all.size());
        for (int i = 0; i < 16; i++) assertEquals(i < 12, all.get(i).online(), "Whoever is online comes first");
        assertTrue(all.stream().allMatch(one -> one.world() == null));
        Folk.before(Standing.UNREACHABLE, () -> Folk.visitor(true, 12));
        assertFalse(odyssey.home.People.told(Model.current()), "Old news says nothing about who is online");
        String person = text("home-visitor-person");
        assertTrue(person.contains("Bartholomew_1702") && person.contains("Online"), person);
        assertTrue(text("home-visitor-many").contains("40 online"));
    }

    @Test
    void someoneNotLinkedYetIsToldHowAndCanOpenDiscord() {
        String told = text("home-unlinked");
        assertTrue(told.contains("Tansy") && told.contains("Link your account") && told.contains("Run /link in Discord") && told.contains("Open Discord"), told);
        assertFalse(told.contains("Find someone") || told.contains("online"), told);
        assertFalse(text("home-unlinked-bare").contains("Open Discord"), "Without a link there is no button");
        Stage stage = stage();
        HomeScenes.play("home-unlinked", stage);
        int before = Folk.opened;
        for (int i = 0; i < 12 && !stage.ui.spoken()[0].equals("Open Discord"); i++) stage.keys(Key.TAB);
        stage.keys(Key.ENTER);
        assertEquals(before + 1, Folk.opened);
        stage.keys(Key.DOWN, Key.ENTER);
        stage.ui.type("x");
        stage.frame(1);
        assertFalse(stage.closed);
    }

    @Test
    void everyStandingSaysOneThingAndNeverACode() {
        for (var where : Standing.values()) {
            String scene = "home-" + where.name().toLowerCase(java.util.Locale.ROOT);
            if (where.name().startsWith("NOT_") || where == Standing.CONNECTED) continue;
            String told = text(scene);
            assertTrue(told.contains("Tansy") && told.contains("Home") && told.contains("Level"), told);
            assertFalse(told.contains("_") || told.matches("(?s).*\\b[45]\\d\\d\\b.*") || told.contains("Find someone"), told);
        }
        assertTrue(text("home-connecting").contains("Signing you in"));
        assertTrue(text("home-unreachable").contains("Can't connect") && text("level-unreachable").contains("Can't connect") && text("shop-unreachable").contains("Can't connect"));
        assertTrue(text("home-uninvited").contains("You need an invitation"));
        assertTrue(text("level-later").contains("Levels aren't on yet") && text("shop-later").contains("The shop isn't open yet"));
        Stage stage = stage();
        HomeScenes.play("home-off", stage);
        int before = Folk.joined;
        for (int i = 0; i < 12 && !stage.ui.spoken()[0].equals("Turn on"); i++) stage.keys(Key.TAB);
        stage.keys(Key.ENTER);
        assertEquals(before + 1, Folk.joined);
    }

    private static boolean shown(Stage stage, float now, String text) { return Screen.labels(stage, now).stream().anyMatch(label -> label.text().equals(text)); }

    private static Memory restarted(Path file, Instant now) throws Exception {
        Folk.gather(12, 4);
        var before = new Memory(file, "me");
        before.see(Model.current(), now);
        before.save(now);
        assertTrue(Files.exists(file));
        return new Memory(file, "me");
    }

    @Test
    void whenTheServerIsSureThatAccessIsGoneNothingStays(@TempDir Path folder) throws Exception {
        var file = folder.resolve("home.txt");
        var now = Instant.parse("2026-12-28T10:31:00Z");
        var none = new Access("none", "me", null, null, null, null, null);
        var unlinked = new Access("unlinked", null, null, null, null, null, null);
        for (boolean loaded : new boolean[] {true, false}) for (Access access : new Access[] {null, unlinked, none}) {
            var memory = restarted(file, now);
            if (loaded) memory.load(now);
            if (access != null) memory.see(new Model.Snapshot(access, Map.of(), null, 0), now);
            assertTrue(memory.told(access == none ? Standing.NOT_INVITED : Standing.NOT_LINKED, access));
            assertFalse(memory.told(Standing.NOT_LINKED, access), "Once is enough");
            memory.save(now);
            assertFalse(Files.exists(file));
            memory.load(now);
            assertEquals(null, memory.past(now), "Nor does it come back with the next connection problem");
        }
    }

    @Test
    void lastTimeIsKeptForOnePlayerWithoutWorldsAndGoesWithTheAccess(@TempDir Path folder) throws Exception {
        var file = folder.resolve("home.txt");
        var then = Instant.parse("2026-12-28T10:31:00Z");
        Folk.gather(150, 10);
        var first = new Memory(file, "me");
        first.see(Model.current(), then);
        first.save(then);
        assertFalse(Files.readString(file).contains("EU7"), "No worlds on the disk");
        var next = new Memory(file, "me");
        next.load(then.plusSeconds(3600));
        var past = next.past(then.plusSeconds(3600));
        assertEquals(then, past.at());
        assertEquals(Model.current().people().size(), past.data().people().size());
        assertEquals(Model.current().me().level(), past.data().me().level());
        assertEquals(null, past.data().access().grant());
        assertEquals(null, next.past(then.plusSeconds(8 * 86400)), "A week is enough");
        var other = new Memory(file, "somebody else");
        other.load(then);
        assertEquals(null, other.past(then));
        first.see(new Model.Snapshot(new Access("guest", "me", List.of(), null, null, "2026-12-28T12:00:00Z", null), java.util.Map.of(), null, 0), then);
        assertTrue(first.past(then) != null);
        assertEquals(null, first.past(then.plusSeconds(7200)), "Nor after a guest pass has ended");
        Files.writeString(file, "nonsense\n{");
        var broken = new Memory(file, "me");
        broken.load(then);
        assertEquals(null, broken.past(then));
    }

    @Test
    void buyingAsksOnceAndARefusalIsShown() {
        Stage stage = stage();
        Folk.Desk desk = new Folk.Desk();
        HomeScenes.shop(stage, desk).click(370, 60);
        stage.click(82, 184);
        assertEquals(0, desk.asked.size());
        stage.click(60, 184);
        assertEquals("buy", desk.asked.getFirst().action());
        assertEquals(1L, desk.asked.getFirst().revision());
        assertEquals(400, desk.asked.getFirst().price());
        assertEquals("frame-ring", desk.asked.getFirst().item());
        stage.click(60, 184);
        assertEquals(1, desk.asked.size(), "A second click while waiting buys nothing");
        desk.answer("too_expensive");
        stage.frame(.6f);
        assertTrue(text("shop-refused").contains("Too expensive"));
        stage.click(82, 184);
        stage.click(60, 184);
        assertEquals(2, desk.asked.size());
        desk.answer(null);
        stage.frame(.7f);
        stage.click(82, 184);
        assertEquals("wear", desk.asked.getLast().action());
        assertEquals("frame", desk.asked.getLast().slot());
        desk.answer(null);
        stage.frame(.8f);
        stage.click(82, 184);
        assertNull(desk.asked.getLast().item(), "Taking it off sends an empty slot");
    }

    @Test
    void aChangedPriceNeedsAnotherConfirmation() {
        Stage stage = stage();
        Folk.Desk desk = new Folk.Desk();
        HomeScenes.shop(stage, desk).click(370, 60);
        stage.click(82, 184);
        var ring = new Lists.Look("frame-ring", "frame", "Ring", 450, false,
            new Lists.Style(null, "ring", null, null, null, null, null), 2, null, null, false);
        Looks.show(new Lists.Shop(540L, 2, List.of(), List.of(ring)));
        assertFalse(shown(stage, .6f, "Yes, buy"));
        stage.click(60, 184);
        assertTrue(desk.asked.isEmpty());
        stage.click(82, 184);
        stage.click(60, 184);
        assertEquals(2L, desk.asked.getFirst().revision());
        assertEquals(450, desk.asked.getFirst().price());
    }

    @Test
    void nobodyElsesWalletAndNothingUnknownIsShown() {
        String shop = text("shop") + text("shop-more");
        assertFalse(shop.contains("Gone") || shop.contains("Later"), shop);
        assertEquals(2, text("home-person").split("540", -1).length, "Only your own shards");
    }

    private static int cards(Stage stage) { return stage.ui.quads.count(); }

    private static void frames(Stage stage, float from, int millis) throws InterruptedException {
        for (int i = 0; i < millis / 20; i++) {
            stage.ui.frame(from + i * .02f, 960, 540, 2, true, false);
            Thread.sleep(20);
        }
    }
}
