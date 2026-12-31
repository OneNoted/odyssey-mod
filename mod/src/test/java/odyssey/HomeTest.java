package odyssey;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import odyssey.home.HomeView;
import odyssey.home.People;
import odyssey.home.PictureView;
import odyssey.net.Lists;
import odyssey.net.Model;
import odyssey.net.Model.Access;
import odyssey.net.Model.Account;
import odyssey.net.Model.Person;
import odyssey.net.Wire;
import odyssey.preview.Folk;
import odyssey.preview.HomeScenes;
import odyssey.preview.Preview;
import odyssey.preview.Preview.Stage;
import odyssey.preview.Wider;
import odyssey.shop.Faces;
import odyssey.shop.Looks;
import odyssey.shop.ShopView;
import odyssey.ui.Key;
import odyssey.ui.Paint;
import odyssey.ui.Type;
import odyssey.ui.Ui;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

final class HomeTest {
    @AfterEach
    void empty() { Model.reset(); }

    private static Stage stage() { return new Stage(Screen.letters(), 2, Screen.MAIN, Screen.ACCENT, true); }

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

    @Test
    void searchCoversNamesAccountsWorldsRolesAndGuests() {
        Folk.gather(12, 4);
        List<People.One> all = People.around(Model.current());
        assertEquals(16, all.size());
        assertEquals(all, People.matching(all, "  "));
        assertEquals("Ostrea", names(People.matching(all, "oSTr")));
        assertEquals("Bartholomew of the Seventeen Quiet Lanterns", names(People.matching(all, "bartholomew_17")));
        assertTrue(People.matching(all, "eu7").stream().allMatch(one -> one.world().equals("EU7")));
        assertTrue(People.matching(all, "guest").stream().allMatch(one -> one.person().guest()));
        assertTrue(People.matching(all, "warden na").stream().allMatch(one -> one.person().role().label().equals("Warden")));
        assertEquals("", names(People.matching(all, "nobody at all")));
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
            stage.ui.frame(2, 960, 540, 2, true, true);
            String person = stage.ui.labels().stream().map(Paint.Label::text).collect(Collectors.joining("|"));
            assertEquals((off & 1) == 0, person.contains("Level "), person);
            assertFalse(person.contains("null"), person);
            stage.ui.type("warden");
            stage.keys(Key.DOWN, Key.ENTER, Key.ESCAPE, Key.ESCAPE);
            for (int x = 60; x < 200 && !stage.ui.title().equals("Shop"); x += 20) stage.click(x, 15);
            assertEquals("Shop", stage.ui.title());
            stage.click(370, 60);
            stage.click(82, 184);
            stage.keys(Key.RIGHT, Key.DOWN, Key.ENTER);
        }
        Folk.shop();
    }

    @Test
    void whatNothingCanDrawIsLeftOut() {
        Folk.without(true, false, true, true);
        assertTrue(Looks.now().shelf.stream().noneMatch(look -> look.kind().equals("greeting")), "Nothing shows a greeting yet");
    }

    @Test
    void aShopWithNothingToBuyAndNothingOwnedIsEmpty() {
        Looks.forget();
        assertTrue(Looks.empty());
        for (boolean owned : new boolean[] {false, true}) {
            Looks.show(new Lists.Shop(0L, 1, List.of(), List.of(new Lists.Look("title-owl", "title", "Night owl", null, owned, new Lists.Style(null, null, "Night owl", null, null, null, null), 1, null, null, false))));
            assertEquals(!owned, Looks.empty());
        }
        Folk.shop();
    }

    @Test
    void aPictureWithoutItsSizeIsShownAnyway() {
        String frame = "{\"type\":\"chat\",\"seq\":4130,\"id\":\"m4130\",\"source\":\"discord\",\"from\":\"900000000000000102\",\"text\":\"look\",\"sent_at\":\"2026-12-28T00:10:12Z\",\"files\":[{\"url\":\"https://cdn.discordapp.com/attachments/1/2/cat.png\",\"name\":\"cat.png\",\"type\":\"image/png\",\"size\":48211}]}";
        Wire.Chat chat = (Wire.Chat) Wire.read(frame, true);
        assertArrayEquals(new int[] {320, 180}, PictureView.expected(chat.files().getFirst()));
        assertArrayEquals(new int[] {320, 180}, PictureView.expected(new Wire.File("u", "n", "image/png", 1, 0, 40)));
        assertArrayEquals(new int[] {640, 4096}, PictureView.expected(new Wire.File("u", "n", "image/png", 1, 640, 90000)));
    }

    @Test
    void aGuestSeesNoWorldsAndTheEndOfTheirVisit() {
        String guest = text("home-guest");
        assertTrue(guest.contains("Guest until 3 Jan") && guest.contains("9 people"), guest);
        assertFalse(guest.contains("online") || guest.contains("EU7"), guest);
    }

    @Test
    void aWorldAGuestMayNotSeeStaysHiddenEvenWhenItArrives() {
        String guest = text("home-guest-leak");
        assertTrue(guest.contains("12 people"), guest);
        assertFalse(guest.matches("(?s).*(EU|NA)\\d.*"), guest);
    }

    @Test
    void aGuestWhoMayReadGuildChatStillGetsNoWorldsAndNobodyFades() {
        String guest = text("home-shared");
        assertTrue(guest.contains("12 people"), guest);
        assertFalse(guest.contains("online") || guest.matches("(?s).*(EU|NA)\\d.*"), guest);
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
        Folk.before(odyssey.net.Standing.UNREACHABLE, () -> Folk.visitor(true, 12));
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
    void noAccessAndAnEndedPassAreSaidInTheirOwnWords() {
        String none = text("home-none"), ended = text("home-ended").replace("|", " ");
        assertTrue(none.contains("Tansy") && none.contains("No access right now"), none);
        assertTrue(ended.contains("Your guest pass ended. Ask for a new one in Discord."), ended);
        assertFalse(ended.contains("No access") || none.contains("Discord") || ended.contains("Find someone"));
    }

    @Test
    void theNormalPageComesByItselfWithAccessAndLeavesWithIt() {
        Stage stage = stage();
        HomeScenes.play("home-unlinked", stage);
        Folk.gather(12, 4);
        stage.ui.frame(2, 960, 540, 2, true, true);
        String told = stage.ui.labels().stream().map(Paint.Label::text).collect(Collectors.joining("|"));
        assertTrue(told.contains("12 online") && !told.contains("Link your account"), told);
        Folk.outside("none", null, null);
        stage.ui.frame(3, 960, 540, 2, true, true);
        assertTrue(stage.ui.labels().stream().anyMatch(label -> label.text().equals("No access right now")));
    }

    @Test
    void everyStandingSaysOneThingAndNeverACode() {
        for (var where : odyssey.net.Standing.values()) {
            String scene = "home-" + where.name().toLowerCase(java.util.Locale.ROOT);
            if (where.name().startsWith("NOT_") || where == odyssey.net.Standing.CONNECTED) continue;
            String told = text(scene);
            assertTrue(told.contains("Tansy") && told.contains("Home") && told.contains("Level") && told.contains("Shop"), told);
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

    @Test
    void everyTitleHasRoomForItsLargeSizeInWiderFontsToo() {
        var nothing = new Model.Snapshot(null, Map.of(), null, 0);
        for (var where : odyssey.net.Standing.values()) {
            String title = odyssey.home.Where.of(new odyssey.home.Door.Now(where, nothing, null, null)).title();
            assertTrue(Screen.letters().width(title, false) * 2 <= 222, title + " takes " + Screen.letters().width(title, false) * 2);
        }
    }

    @Test
    void whatWeKnewStaysAndIsMarkedAsOld() {
        for (String page : new String[] {"home-old", "level-old", "shop-old"}) {
            String told = text(page);
            assertTrue(told.contains("Can't connect") && told.contains("As of 10:31"), told);
        }
        String home = text("home-old");
        assertTrue(home.contains("16 people") && !home.contains("online") && !home.matches("(?s).*(EU|NA)\\d.*"), home);
        assertFalse(text("home").contains("As of"));
        Stage stage = stage();
        Folk.Desk desk = new Folk.Desk();
        HomeScenes.shop(stage, desk);
        Folk.before(odyssey.net.Standing.UNREACHABLE, () -> Folk.gather(12, 4));
        stage.frame(1);
        stage.click(370, 60);
        stage.click(82, 184);
        stage.click(60, 184);
        assertEquals(0, desk.asked.size(), "Nothing can be bought without a connection");
        Folk.gather(12, 4);
    }

    @Test
    void aQuestionStillOpenWhenTheConnectionDropsBuysNothing() {
        for (boolean mouse : new boolean[] {true, false}) for (int[] look : new int[][] {{370, 60}, {250, 130}, {250, 60}}) {
            Stage stage = stage();
            Folk.Desk desk = new Folk.Desk();
            HomeScenes.shop(stage, desk).click(look[0], look[1]);
            if (look[0] == 370) {
                stage.click(82, 184);
                assertTrue(shown(stage, .5f, "Yes, buy"));
            }
            for (int i = 0; i < 30 && !mouse && !stage.ui.spoken()[0].matches("Yes, buy|Wear|Take off"); i++) stage.keys(Key.TAB);
            Folk.before(odyssey.net.Standing.UNREACHABLE, () -> Folk.gather(12, 4));
            stage.frame(1);
            if (mouse) for (int x = 40; x < 130; x += 6) stage.click(x, 184);
            else stage.keys(Key.ENTER, Key.ENTER);
            assertEquals(0, desk.asked.size(), "Without a connection nothing is asked for");
            assertFalse(shown(stage, 1.5f, "Yes, buy"), "The question is gone");
            Folk.gather(12, 4);
            assertFalse(shown(stage, 2, "Yes, buy"), "And doesn't come back by itself");
        }
    }

    private static boolean shown(Stage stage, float now, String text) {
        stage.ui.invalidate();
        stage.ui.frame(now, 960, 540, 2, true, true);
        return stage.ui.labels().stream().anyMatch(label -> label.text().equals(text));
    }

    private static odyssey.home.Memory restarted(java.nio.file.Path file, java.time.Instant now) throws Exception {
        Folk.gather(12, 4);
        var before = new odyssey.home.Memory(file, "me");
        before.see(Model.current(), now);
        before.save(now);
        assertTrue(java.nio.file.Files.exists(file));
        return new odyssey.home.Memory(file, "me");
    }

    @Test
    void whenTheServerIsSureThatAccessIsGoneNothingStays(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        var file = folder.resolve("home.txt");
        var now = java.time.Instant.parse("2026-12-28T10:31:00Z");
        var none = new Access("none", "me", null, null, null, null, null);
        var unlinked = new Access("unlinked", null, null, null, null, null, null);
        for (boolean loaded : new boolean[] {true, false}) for (Access access : new Access[] {null, unlinked, none}) {
            var memory = restarted(file, now);
            if (loaded) memory.load(now);
            if (access != null) memory.see(new Model.Snapshot(access, Map.of(), null, 0), now);
            assertTrue(memory.told(access == none ? odyssey.net.Standing.NOT_INVITED : odyssey.net.Standing.NOT_LINKED, access));
            assertFalse(memory.told(odyssey.net.Standing.NOT_LINKED, access), "Once is enough");
            memory.save(now);
            assertFalse(java.nio.file.Files.exists(file));
            memory.load(now);
            assertEquals(null, memory.past(now), "Nor does it come back with the next connection problem");
        }
    }

    @Test
    void aConnectionThatFailsNeverDeletesWhatWeKnew(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        var file = folder.resolve("home.txt");
        var now = java.time.Instant.parse("2026-12-28T10:31:00Z");
        var unsure = new Access("none", null, null, null, null, null, null);
        for (boolean loaded : new boolean[] {true, false}) for (var standing : odyssey.net.Standing.values()) {
            if (standing == odyssey.net.Standing.NOT_LINKED) continue;
            var memory = restarted(file, now);
            if (loaded) memory.load(now);
            boolean open = standing == odyssey.net.Standing.NOT_INVITED;
            if (open) memory.see(new Model.Snapshot(unsure, Map.of(), null, 0), now);
            assertFalse(memory.told(standing, open ? unsure : null), standing + " says nothing about access");
            assertFalse(memory.told(standing, new Access("member", "me", List.of(), true, null, null, null)), "The old access is no proof that it ended");
            memory.save(now);
            assertTrue(java.nio.file.Files.exists(file), standing.name());
            memory.load(now);
            assertTrue(memory.past(now) != null, standing.name());
        }
    }

    @Test
    void aShortDropShowsNothing() {
        var calm = new odyssey.home.Calm();
        var on = odyssey.net.Standing.CONNECTED;
        var off = odyssey.net.Standing.UNREACHABLE;
        long second = 1_000_000_000L;
        assertEquals(off, calm.show(off, 0), "The first failure shows at once");
        assertEquals(on, calm.show(on, second));
        assertEquals(on, calm.show(off, 2 * second));
        assertEquals(on, calm.show(odyssey.net.Standing.CONNECTING, 6 * second));
        assertEquals(on, calm.show(on, 6 * second));
        assertEquals(on, calm.show(off, 20 * second), "Every drop has its own five seconds");
        assertEquals(off, calm.show(off, 25 * second));
        calm.show(on, 26 * second);
        assertEquals(odyssey.net.Standing.NOT_LINKED, calm.show(odyssey.net.Standing.NOT_LINKED, 27 * second), "Losing access shows at once");
    }

    @Test
    void lastTimeIsKeptForOnePlayerWithoutWorldsAndGoesWithTheAccess(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        var file = folder.resolve("home.txt");
        var then = java.time.Instant.parse("2026-12-28T10:31:00Z");
        Folk.gather(150, 10);
        var first = new odyssey.home.Memory(file, "me");
        first.see(Model.current(), then);
        first.save(then);
        assertFalse(java.nio.file.Files.readString(file).contains("EU7"), "No worlds on the disk");
        var next = new odyssey.home.Memory(file, "me");
        next.load(then.plusSeconds(3600));
        var past = next.past(then.plusSeconds(3600));
        assertEquals(then, past.at());
        assertEquals(Model.current().people().size(), past.data().people().size());
        assertEquals(Model.current().me().level(), past.data().me().level());
        assertEquals(null, past.data().access().grant());
        assertEquals(null, next.past(then.plusSeconds(8 * 86400)), "A week is enough");
        var other = new odyssey.home.Memory(file, "somebody else");
        other.load(then);
        assertEquals(null, other.past(then));
        first.see(new Model.Snapshot(new Access("guest", "me", List.of(), null, null, "2026-12-28T12:00:00Z", null), java.util.Map.of(), null, 0), then);
        assertTrue(first.past(then) != null);
        assertEquals(null, first.past(then.plusSeconds(7200)), "Nor after a guest pass has ended");
        java.nio.file.Files.writeString(file, "nonsense\n{");
        var broken = new odyssey.home.Memory(file, "me");
        broken.load(then);
        assertEquals(null, broken.past(then));
    }

    @Test
    void someoneOpensWithTheKeyboardAndEscapeGoesBackStepByStep() {
        Stage stage = stage();
        HomeScenes.home(stage, () -> Folk.gather(150, 10));
        stage.ui.type("ostr");
        stage.frame(.5f);
        stage.keys(Key.DOWN, Key.DOWN, Key.ENTER);
        assertTrue(stage.ui.spoken()[0].startsWith("Ostr"), stage.ui.spoken()[0]);
        stage.keys(Key.ESCAPE);
        assertFalse(stage.closed);
        stage.keys(Key.ESCAPE);
        assertFalse(stage.closed);
        stage.keys(Key.ESCAPE);
        assertTrue(stage.closed);
    }

    @Test
    void everybodyHasANameUnderTheirWorldAndOnlyWhatIsNearIsDrawn() {
        Stage stage = stage();
        var asked = new java.util.HashSet<String>();
        stage.plain = true;
        HomeScenes.home(stage, () -> Folk.gather(150, 10));
        stage.ui.open(new HomeView(new Faces() {
            @Override
            public int slot(String account) {
                asked.add(account);
                return 5;
            }

            @Override
            public int version() { return 0; }
        }, HomeScenes.CLOCK, Folk.DOOR), 0);
        stage.frame(0);
        assertTrue(asked.size() < 60, asked.size() + " faces");
        List<String> said = stage.ui.labels().stream().map(Paint.Label::text).toList();
        assertTrue(said.contains("150 online") && said.contains("EU7, with you"), said.toString());
        for (People.One one : People.around(Model.current())) {
            stage.press("person " + one.person().id());
            assertTrue(stage.ui.on("person " + one.person().id()) && stage.ui.labels().stream().anyMatch(label -> label.scale() == 2 && label.text().equals(one.person().name())) || one.person().name().length() > 11, one.person().name());
        }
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
    void whatYouCannotPayForCannotBeBought() {
        Stage stage = stage();
        Folk.Desk desk = new Folk.Desk();
        HomeScenes.shop(stage, desk).click(370, 130);
        stage.click(82, 184);
        stage.click(60, 184);
        assertEquals(0, desk.asked.size());
        assertTrue(text("shop-dear").contains("960"));
    }

    @Test
    void nobodyElsesWalletAndNothingUnknownIsShown() {
        String shop = text("shop") + text("shop-more");
        assertFalse(shop.contains("Gone") || shop.contains("Later"), shop);
        assertEquals(2, text("home-person").split("540", -1).length, "Only your own shards");
    }

    @ParameterizedTest
    @ValueSource(strings = {"home", "home-one", "home-many", "home-person", "home-find", "home-guest", "home-bare", "home-elsewhere", "shop", "shop-sure", "shop-refused", "shop-dear", "shop-more", "picture", "picture-narrow", "picture-wide", "picture-tiny", "picture-huge", "picture-loading", "picture-failed", "picture-lost", "home-early", "home-unlinked", "home-unlinked-bare", "home-none", "home-ended", "home-shared"})
    void noTextTouchesAnotherOrLeavesTheWindow(String scene) {
        for (Type type : new Type[] {Screen.letters(), new Wider(Screen.letters())}) {
            List<Paint.Label> all = labels(scene, type);
            for (Paint.Label a : all) {
                int right = a.x() + type.width(a.text(), a.bold()) * a.scale();
                assertTrue(a.x() >= 24 && right <= 457, a.text() + " runs from " + a.x() + " to " + right);
                for (Paint.Label b : all) if (a != b && a.factor() == b.factor())
                    assertFalse(a.x() < b.x() + type.width(b.text(), b.bold()) * b.scale() - 1 && b.x() < right - 1 && a.y() < b.y() + 8 * b.scale() && b.y() < a.y() + 8 * a.scale(), a.text() + " touches " + b.text());
            }
        }
    }

    @Test
    void theWheelTurnsTheShopsPagesOverACardToo() {
        for (int[] at : new int[][] {{330, 120}, {300, 60}, {308, 96}}) {
            Stage stage = stage();
            HomeScenes.shop(stage, new Folk.Desk());
            stage.point(at[0], at[1]);
            int before = cards(stage);
            stage.ui.wheel(-1);
            stage.frame(1);
            assertTrue(cards(stage) < before, "The second page is shorter, turned at " + at[0] + ", " + at[1]);
            stage.ui.wheel(1);
            stage.frame(2);
            assertEquals(before, cards(stage));
        }
    }

    private static int cards(Stage stage) { return stage.ui.quads.count(); }

    @Test
    void namesFromManyFontPagesStillFitTheLayers() {
        Type mixed = new Type() {
            @Override
            public int width(String text, boolean bold) { return Screen.letters().width(text, bold); }

            @Override
            public boolean shape(String text, boolean bold, Glyphs out) {
                int[] n = {0};
                return Screen.letters().shape(text, bold, (x0, y0, x1, y1, u0, v0, u1, v1, page, gray) -> out.glyph(x0, y0, x1, y1, u0, v0, u1, v1, n[0]++ % 5 == 0 ? 4 : n[0] % 7 == 0 ? 6 : 0, gray));
            }
        };
        Stage stage = new Stage(mixed, 2, Screen.MAIN, Screen.ACCENT, false);
        HomeScenes.home(stage, () -> Folk.gather(150, 10));
        assertEquals(4, stage.ui.quads.layers());
        stage.ui.wheel(-3);
        stage.frame(.5f);
        assertEquals(4, stage.ui.quads.layers());
        assertEquals(stage.ui.quads.count(), stage.ui.quads.first(4));
    }

    private static Type mixed(Type type) {
        return new Type() {
            @Override
            public int width(String text, boolean bold) { return type.width(text, bold); }

            @Override
            public boolean shape(String text, boolean bold, Glyphs out) {
                int[] n = {0};
                return type.shape(text, bold, (x0, y0, x1, y1, u0, v0, u1, v1, page, gray) -> out.glyph(x0, y0, x1, y1, u0, v0, u1, v1, n[0]++ % 3 == 0 ? 4 : 0, gray));
            }
        };
    }

    private static List<Paint.Label> sixTabs(Ui ui) {
        Map<String, Supplier<Ui.View>> tabs = new LinkedHashMap<>();
        for (String name : List.of("Home", "Shop", "Lookup", "Map", "Level", "Settings")) tabs.put(name, () -> ui.view());
        ui.tabs(tabs);
        ui.frame(2, 480, 270, 1, true, true);
        return ui.labels();
    }

    @ParameterizedTest
    @ValueSource(strings = {"map", "map-search"})
    void sixTabsLeaveRoomForTheField(String scene) {
        for (Type type : new Type[] {Screen.letters(), new Wider(Screen.letters())}) {
            Ui ui = Preview.shot(scene, type, 1, Screen.MAIN, Screen.ACCENT).ui();
            List<Paint.Label> labels = sixTabs(ui);
            ui.frame(3, 480, 270, 1, true, false);
            int[] row = odyssey.ui.Spans.of(ui);
            assertTrue(row[0] + 4 <= row[1], scene + ": the tabs end at " + row[0] + ", the field starts at " + row[1]);
            assertTrue(row[2] >= 60, scene + ": only " + row[2] + " dots to type in");
            for (Paint.Label a : labels) for (Paint.Label b : labels) if (a != b && a.y() < 30 && b.y() < 30)
                assertFalse(a.x() < b.x() + type.width(b.text(), b.bold()) - 1 && b.x() < a.x() + type.width(a.text(), a.bold()) - 1, a.text() + " touches " + b.text());
        }
    }

    @Test
    void theMapKeepsItsLayerBetweenLettersFromManyPages() {
        Ui ui = Preview.shot("map", mixed(Screen.letters()), 2, Screen.MAIN, Screen.ACCENT).ui();
        int layers = ui.quads.layers(), charts = 0;
        assertTrue(layers > 1);
        for (int i = 0; i < layers; i++) if (ui.quads.chart(i)) charts++;
        assertEquals(1, charts);
    }

    @Test
    void aFaceThatArrivesLeavesTheNameBesideItAlone() {
        int[] seen = {0};
        Faces arriving = new Faces() {
            @Override
            public int slot(String account) { return seen[0] == 0 ? -1 : 5; }

            @Override
            public int version() { return seen[0]; }
        };
        Folk.gather(12, 0);
        Stage stage = new Stage(Screen.letters(), 2, Screen.MAIN, Screen.ACCENT, false);
        stage.ui.open(new HomeView(arriving, HomeScenes.CLOCK, Folk.DOOR), 0);
        stage.frame(0);
        stage.ui.invalidate();
        stage.frame(2);
        stage.ui.invalidate();
        stage.frame(2.5f);
        int before = stage.ui.quads.count();
        seen[0] = 1;
        stage.frame(3);
        assertEquals(15, stage.ui.quads.count() - before, "Only 12 faces and your own three are new, and nothing fades out");
    }

    @Test
    void aPageWithoutFacesEndsTheLookupsOfThePageBefore(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        var asked = new java.util.concurrent.atomic.AtomicInteger();
        var painted = new java.util.concurrent.atomic.AtomicInteger();
        var portraits = new odyssey.shop.Portraits(folder.resolve("heads.txt"), null, "test", account -> {
            asked.incrementAndGet();
            return "";
        });
        Faces faces = new Faces() {
            @Override
            public int slot(String account) {
                portraits.show(account);
                portraits.ask(account, null, System.nanoTime());
                return -1;
            }

            @Override
            public int version() {
                portraits.seen();
                return 0;
            }

            @Override
            public void paint() {
                painted.incrementAndGet();
                portraits.paint();
            }
        };
        Folk.gather(12, 0);
        Stage stage = stage();
        stage.ui.open(new HomeView(faces, HomeScenes.CLOCK, Folk.DOOR), 0);
        frames(stage, 0, 1300);
        int home = asked.get();
        assertTrue(home >= 2, "Frames that repaint nothing keep the lookups going");
        int before = painted.get();
        stage.ui.invalidate();
        stage.ui.frame(1.5f, 960, 540, 2, true, false);
        assertTrue(painted.get() > before, "Every repaint counts, even when no data changed");
        odyssey.shop.Looks.forget();
        stage.ui.open(new ShopView(faces, (action, answer) -> {}, () -> {}, Folk.DOOR), 2);
        frames(stage, 2, 100);
        int left = asked.get();
        frames(stage, 3, 1200);
        assertEquals(left, asked.get());
        Folk.gather(12, 0);
    }

    private static void frames(Stage stage, float from, int millis) throws InterruptedException {
        for (int i = 0; i < millis / 20; i++) {
            stage.ui.frame(from + i * .02f, 960, 540, 2, true, false);
            Thread.sleep(20);
        }
    }

    @Test
    void everyNameHasItsOwnNumber() {
        var numbers = new java.util.HashSet<Long>();
        for (String region : new String[] {"NA", "EU", "AS", "WC"}) for (int i = 1; i < 1000; i++) assertTrue(numbers.add(odyssey.ui.Paint.number(region + i)), region + i);
        assertTrue(numbers.add(odyssey.ui.Paint.number("Aa")) && numbers.add(odyssey.ui.Paint.number("BB")));
    }

    @Test
    void anArrivingFaceNeverComesFromAnotherRow() {
        String[] late = {null};
        int[] version = {0};
        Faces faces = new Faces() {
            @Override
            public int slot(String account) { return account.equals(late[0]) && version[0] == 0 ? -1 : 5; }

            @Override
            public int version() { return version[0]; }
        };
        Folk.gather(150, 0);
        int flying = 0, tried = 0;
        for (Person person : List.copyOf(Model.current().people().values())) {
            late[0] = person.accounts().getFirst().uuid();
            version[0] = 0;
            Stage stage = new Stage(Screen.letters(), 2, Screen.MAIN, Screen.ACCENT, false);
            stage.ui.open(new HomeView(faces, HomeScenes.CLOCK, Folk.DOOR), 0);
            for (float at : new float[] {0, 2, 3, 4}) {
                stage.ui.invalidate();
                stage.ui.frame(at, 960, 540, 2, false, false);
            }
            int before = stage.ui.quads.count();
            version[0] = 1;
            stage.ui.frame(5, 960, 540, 2, false, false);
            if (stage.ui.quads.count() <= before) continue;
            tried++;
            for (int i = 0; i < stage.ui.quads.count(); i++) if (stage.ui.quads.shift(i, 5, false) != 0 || stage.ui.quads.shift(i, 5, true) != 0) {
                flying++;
                break;
            }
        }
        assertTrue(tried > 20, tried + " faces were on screen");
        assertEquals(0, flying, "of " + tried + " arriving faces made something fly");
    }

    @Test
    void aStillScreenRepaintsNothing() {
        Stage stage = stage();
        HomeScenes.home(stage, () -> Folk.gather(150, 10));
        assertFalse(stage.ui.frame(2, 960, 540, 2, true, false));
    }
}
