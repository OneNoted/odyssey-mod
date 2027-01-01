package odyssey.play;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.client.gui.screens.ChatScreen;
import odyssey.game.LocalChat;
import odyssey.game.Strangers;
import odyssey.net.Model;
import odyssey.net.Standing;
import odyssey.platform.Client;
import odyssey.settings.Settings;
import odyssey.shop.Looks;
import odyssey.ui.Told;

@SuppressWarnings("UnstableApiUsage")
public final class HomeRun extends Script {
    private static final List<String> QUESTS = List.of("Complete 2 guild raids", "Earn 950M guild XP", "Finish 8 world events", "Fight 100 wars together");
    private static final List<String> TABS = List.of("Home", "Level", "Quests", "Shop", "Lookup", "Map", "Settings");
    private static final String EVENT = "Boat race";

    HomeRun(Script from) { super(from); }

    private static String told() { return Told.of(ui()); }
    private static boolean filled(boolean event) { return QUESTS.stream().allMatch(told()::contains) && told().contains(EVENT) == event; }
    private static boolean bare() { return QUESTS.stream().noneMatch(told()::contains) && !told().contains(EVENT) && !told().contains("As of"); }
    private static long coins() { return Model.current().me().coins(); }

    private static boolean tabbed() {
        Looks looks = Looks.now();
        return List.copyOf(LocalChat.tabs()).equals(looks == null || looks.shelf.isEmpty() ? TABS.stream().filter(tab -> !tab.equals("Shop")).toList() : TABS);
    }

    private void crowd(int size) {
        tell("/crowd/" + size);
        game.waitFor(mc -> Model.current().people().size() == 2 + size + size / 12, 100);
    }

    private void until(Standing standing, int ticks) {
        game.waitFor(mc -> LocalChat.standing() == standing, ticks);
        game.waitTicks(4);
        check("it says " + standing, HomeRun::tabbed);
    }

    private void night(boolean on) {
        command(on ? "time set 18000" : "time set 1500");
        game.waitTicks(20);
    }

    private void meadow() {
        command("gamemode creative @a", "weather clear", "tp @a 600 200 600");
        game.waitTicks(100);
        command("execute as @a at @s positioned over motion_blocking_no_leaves run tp @s ~ ~3 ~ -35 2");
        game.waitTicks(160);
        join();
        game.waitFor(mc -> LocalChat.tabs().contains("Quests"), 200);
    }

    void menu() {
        meadow();
        show("Home");
        game.waitTicks(320);
        for (boolean dark : new boolean[] {false, true}) {
            night(dark);
            for (String page : List.of("Home", "Level", "Quests", "Lookup", "Settings")) {
                show(page);
                game.waitTicks(40);
                if (page.equals("Quests")) press("Finish 8 world events");
                input.setCursorPos(4, 4);
                game.waitTicks(20);
                shot(page + (dark ? "-night" : "-day"));
            }
        }
        shut();
    }

    private void report() {
        check("a crash is offered once, in chat", () -> LocalChat.contains("The game crashed last time."));
        game.runOnClient(mc -> LocalChat.said("our private plan"));
        slash(" report The map is black");
        game.waitTicks(20);
        still("report");
        press("Send");
        game.waitFor(mc -> told().contains("Report sent"), 200);
        String got = tell("/report");
        check("the report has the words, the log and the crash", () -> got.contains("The map is black") && got.contains("Loading Minecraft") && got.contains("made up crash"));
        check("chat and the folder's name stay here", () -> !got.contains("our private plan") && !got.contains(System.getProperty("user.home")));
        press("Done");
        check("Done goes back to the game", () -> Client.shown() == null);
        show("Settings");
        press("Report a bug");
        game.waitTicks(20);
        press(ESCAPE, 4);
        check("Esc after opening it from Settings goes back to the game", () -> Client.shown() == null);
        show("Settings");
        shut();
    }

    void play() {
        try {
            var folder = java.nio.file.Files.createDirectories(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("crash-reports"));
            java.nio.file.Files.writeString(folder.resolve("crash-test-client.txt"), "made up crash");
        } catch (java.io.IOException failed) { throw new AssertionError(failed); }
        wynncraft();
        join();
        report();
        for (int size : new int[] {1, 12, 150}) {
            crowd(size);
            open("home");
            shot("home-" + size);
            shut();
        }
        look(false);
        open("home");
        shot("home-150-dark");
        input.typeChars("ostr");
        game.waitTicks(10);
        shot("home-find");
        press("Ostrea");
        game.waitTicks(10);
        shot("home-person");
        shut();
        look(true);
        shop();
        finish();
        picture();
        tell("/visit");
        tell("/crowd/12");
        game.waitFor(mc -> Model.current().access().guest() && Model.current().people().size() > 5, 60);
        open("home");
        shot("home-guest");
        shut();
    }

    private void quiet(String when) {
        shut();
        game.waitTicks(20);
        int looked = Strangers.LOOKUPS.size(), loaded = Strangers.DOWNLOADS.size();
        game.waitTicks(80);
        check("nothing starts in four seconds with Home closed, " + when, () -> Strangers.LOOKUPS.size() == looked && Strangers.DOWNLOADS.size() == loaded);
    }

    private void quests() {
        tell("/as/member");
        until(Standing.CONNECTED, 60);
        show("Quests");
        game.waitFor(mc -> told().contains(EVENT), 200);
        check("the Quests page opens and fills, the event included", () -> filled(true) && !told().contains("As of"));
        shot("quests-filled");
        tell("/down");
        game.waitTicks(60);
        check("three seconds without a connection show nothing", () -> LocalChat.standing() == Standing.CONNECTED);
        until(Standing.UNREACHABLE, 200);
        check("without a connection it says so, marks the quests as old and leaves out the event", () -> filled(false) && told().contains("Can't connect") && told().contains("As of"));
        shot("quests-old");
        tell("/up");
        until(Standing.CONNECTED, 1200);
        game.waitFor(mc -> told().contains(EVENT), 200);
        check("it fills itself when the server is back", () -> filled(true) && !told().contains("As of"));
        tell("/as/unlinked");
        until(Standing.NOT_LINKED, 60);
        check("nothing of it is left once the account is unlinked", () -> bare() && told().contains("Link your account"));
        shot("quests-unlinked");
        tell("/as/member");
        until(Standing.CONNECTED, 60);
        shut();
    }

    private void remembered() {
        game.runOnClient(mc -> LocalChat.kick());
        until(Standing.AWAY, 60);
        check("last time is kept for the next start", LocalChat::remembered);
        tell("/stranger");
        game.runOnClient(mc -> LocalChat.connect(PORT));
        until(Standing.NOT_LINKED, 200);
        game.waitTicks(20);
        check("a sign-in refused as not linked deletes it, without any access frame", () -> !LocalChat.remembered() && Model.current().access() == null);
        game.runOnClient(mc -> LocalChat.kick());
        until(Standing.AWAY, 60);
        show("Quests");
        check("and nothing old comes back", () -> bare() && told().contains("Join Wynncraft"));
        shot("quests-left");
        shut();
        tell("/friend");
    }

    private void shop() {
        open("shop");
        shot("shop");
        press("Ring");
        press("Buy");
        game.waitTicks(8);
        shot("shop-sure");
        press("Yes, buy");
        game.waitTicks(10);
        shot("shop-refused");
        check("the refusal took nothing", () -> coins() == 540);
        press("Buy");
        press("Yes, buy");
        game.waitTicks(16);
        check("the second try bought it", () -> coins() == 140);
        press("Wear");
        game.waitTicks(16);
        check("and it is worn", () -> "frame-ring".equals(Model.current().me().look().get("frame")));
        shot("shop-worn");
        aim(330, 120);
        for (int page = 1; page >= 0; page--) {
            int to = page;
            input.scroll(to == 1 ? -1 : 1);
            game.waitTicks(10);
            check("the wheel over a card turns to page " + (to + 1), () -> LocalChat.shopPage() == to);
            if (to == 1) shot("shop-more");
        }
        shut();
    }

    private void finish() {
        game.runOnClient(mc -> LocalChat.system("Event Completed"));
        game.waitTicks(40);
        check("a finished world event reaches the server once", () -> Model.current().me().quests().stream().anyMatch(quest -> quest.id().equals("w12") && quest.done() == 6));
    }

    private void picture() {
        type("a draft");
        game.runOnClient(mc -> LocalChat.picture());
        game.waitTicks(20);
        still("picture");
        Set<Integer> frames = new TreeSet<>();
        for (int i = 0; i < 30; i++) {
            frames.add(game.computeOnClient(mc -> LocalChat.frame()));
            game.waitTick();
        }
        check("the GIF moves, it showed the frames " + frames, () -> frames.size() > 3);
        int[] middle = game.computeOnClient(mc -> new int[] {mc.getWindow().getWidth() / 2, mc.getWindow().getHeight() / 2});
        input.setCursorPos(middle[0], middle[1]);
        tap();
        check("a click on the picture keeps it", LocalChat::large);
        input.setCursorPos(8, 8);
        tap();
        kept("a click beside it");
        game.runOnClient(mc -> LocalChat.picture());
        game.waitTicks(4);
        press(ESCAPE, 2);
        kept("Esc");
        game.runOnClient(mc -> LocalChat.picture());
        game.waitTicks(4);
        tell("/gone");
        game.waitFor(mc -> !LocalChat.large(), 60);
        kept("deleting the message");
        shut();
    }

    private void kept(String how) { check(how + " closes only the picture and keeps the draft", () -> !LocalChat.large() && Client.shown() instanceof ChatScreen screen && LocalChat.draft(screen).equals("a draft")); }
}
