package odyssey.game;

import com.google.gson.Gson;
import com.mojang.blaze3d.platform.InputConstants;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ChatScreen;
import odyssey.Brand;
import odyssey.net.Bridge;
import odyssey.net.Model;
import odyssey.net.Server;
import odyssey.net.Wire;
import odyssey.platform.Client;

@SuppressWarnings("UnstableApiUsage")
public final class HallRun {
    private record Account(UUID uuid, String name) {}
    private final HttpClient http = HttpClient.newHttpClient();
    private final ClientGameTestContext game;
    private final TestInput input;
    private final Consumer<String> shot;
    private final List<String> messages = new ArrayList<>();
    private volatile int accepted, sessions;
    private static final String DEPARTED = "See you at the docks";
    private boolean quoted, requestedImage, replayedGuest, pinged;
    private int ended;
    private boolean refused;
    private final boolean extended = Boolean.getBoolean("play.extended");
    private volatile long started;

    public HallRun(ClientGameTestContext game, Consumer<String> shot) {
        this.game = game;
        this.input = game.getInput();
        this.shot = shot;
    }

    private static String origin(String service) {
        return "http://127.0.0.1:" + Integer.parseInt(System.getProperty("play." + service));
    }

    private String request(String service, String path, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(origin(service) + path)).timeout(Duration.ofSeconds(15));
        if (body != null) request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        var answer = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        if (answer.statusCode() / 100 != 2) throw new AssertionError(path + " returned " + answer.statusCode());
        return answer.body();
    }

    private void step(String name) throws Exception {
        System.out.println("[play] Hall " + name);
        started = System.nanoTime();
        request("control", "/step/" + name, "");
    }

    private void watch(Wire.News news) {
        if (news instanceof Wire.Chat chat) {
            messages.add(chat.text());
            if ("Ready @Warden".equals(chat.text())) pinged = Boolean.TRUE.equals(chat.ping());
            if (DEPARTED.equals(chat.text())) {
                replayedGuest = "channel".equals(chat.source()) && "900000000000000109".equals(chat.from())
                    && "Lark".equals(chat.author()) && !Model.current().people().containsKey(chat.from());
            }
            if ("Welcome back".equals(chat.text()) && chat.reply() != null && "Before restart".equals(chat.reply().text())) quoted = true;
        }
        if (news instanceof Wire.Ack ack && "unknown_message".equals(ack.reason())) refused = true;
        if (news instanceof Wire.Ack ack && ack.ok()) {
            accepted++;
            requestedImage |= ack.image() != null;
        }
        if (news instanceof Wire.Notice n && "guest_ended".equals(n.code())) ended++;
        if (news instanceof Model.Access access) {
            sessions++;
            System.out.printf("[play] access %s, %d ms from step start, %d accounts, relay %b%n", access.state(),
                (System.nanoTime() - started) / 1000000, access.accounts() == null ? 0 : access.accounts().size(), access.grant() != null);
        }
    }

    private void await(BooleanSupplier done) {
        long from = System.nanoTime();
        game.waitFor(mc -> done.getAsBoolean(), 400);
        System.out.printf("[play] wait %d ms%n", (System.nanoTime() - from) / 1000000);
        game.waitTicks(2);
    }

    private void access(String state) {
        await(() -> Model.current().access() != null && state.equals(Model.current().access().state()));
    }

    private void type(String text) {
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        input.typeChars(text);
        game.waitTicks(2);
    }

    private void send(String text, int count) {
        type(text);
        input.pressKey(InputConstants.KEY_RETURN);
        await(() -> accepted == count && Client.shown() == null);
    }

    private void checkDraft(String text) {
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(4);
        if (!game.computeOnClient(mc -> Client.shown() instanceof ChatScreen && ChatBar.guard(text) && !Chat.reading()))
            throw new AssertionError("Lost a private draft");
    }

    private void erase(String text) {
        for (int i = 0; i < text.length(); i++) input.pressKey(InputConstants.KEY_BACKSPACE);
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(3);
    }

    public void play() {
        var watch = Model.events(this::watch);
        try {
            var accounts = new Gson().fromJson(request("control", "/accounts", null), Account[].class);
            var first = accounts[0];
            var ready = new java.util.concurrent.CountDownLatch(1);
            var user = new Server.Player(first.uuid(), first.name(), proof -> {
                if (!ready.await(10, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("Missing pre-login packet");
                request("mojang", "/session/minecraft/join",
                    "{\"selectedProfile\":\"" + first.uuid() + "\",\"serverId\":\"" + proof + "\"}");
            });
            started = System.nanoTime();
            game.runOnClient(mc -> {
                Chat.bridge = new Bridge(new Server(origin("hall"), true), user, net.minecraft.SharedConstants.getCurrentVersion().name());
                try { GuardRun.blockedLine("Before sign-in"); }
                finally { ready.countDown(); }
            });
            access("unlinked");
            shot.accept("hall-link");
            step("link");
            access("guest");
            var guest = Model.current().access();
            if (guest.relay() != null || !Boolean.FALSE.equals(guest.guild_chat())) throw new AssertionError("Guest has guild access");
            System.out.println("[play] guest access from Hall has guild_chat=false and no relay");
            game.runOnClient(mc -> GuardRun.blockedLine("While a guest"));
            step("guest");
            await(() -> messages.contains("Welcome guest"));
            if (messages.contains("Guild only")) throw new AssertionError("Guild text reached a guest");
            type("/" + Brand.COMMAND + " chat");
            input.pressKey(InputConstants.KEY_RETURN);
            game.waitTicks(3);
            send("Hello from guest", 1);
            type("Unfinished draft");
            shot.accept("hall-guest");
            step("revoke");
            access("none");
            if (extended) await(() -> ended == 1);
            checkDraft("Unfinished draft");
            shot.accept("hall-revoked");
            erase("Unfinished draft");
            step("member");
            access("member");
            await(Chat::reading);
            String owner = Model.current().access().person();
            shot.accept("hall-member");
            step("second");
            await(() -> Model.current().access().accounts().stream().anyMatch(a -> accounts[1].uuid().toString().equals(a.uuid())));
            if (!owner.equals(Model.current().access().person())) throw new AssertionError("Person changed");
            send("Before restart", 2);
            if (extended) {
                game.runOnClient(mc -> {
                    int reads = odyssey.play.Run.ChatFault.reads;
                    LocalChat.item();
                    if (odyssey.play.Run.ChatFault.reads != reads + 1 || GuardRun.relays != 1) throw new AssertionError("Expected only the member item to be relayed");
                });
                await(() -> requestedImage);
                System.out.println("[play] member item read and relayed once");
                step("item");
                String draft = odyssey.chat.Lines.reply("missing") + "Unsent reply";
                type(draft);
                input.pressKey(InputConstants.KEY_RETURN);
                input.holdKey(InputConstants.KEY_W);
                try {
                    await(() -> refused);
                    game.waitTicks(4);
                    if (!game.computeOnClient(mc -> Client.shown() == null)) throw new AssertionError("Refusal interrupted walking");
                } finally { input.releaseKey(InputConstants.KEY_W); }
                input.pressKey(InputConstants.KEY_T);
                game.waitTicks(3);
                if (!game.computeOnClient(mc -> ChatBar.guard(draft))) throw new AssertionError("Missing refused reply");
                shot.accept("hall-refused");
                erase(draft);
                type("Restart draft");
                shot.accept("hall-before");
            }
            int before = sessions;
            step("restart");
            if (extended) {
                await(() -> !Chat.connection().online());
                checkDraft("Restart draft");
                shot.accept("hall-restart");
            }
            await(() -> sessions > before && Chat.reading() && Chat.connection().online());
            if (extended) {
                await(() -> messages.contains(DEPARTED));
                if (!replayedGuest || !game.computeOnClient(mc -> LocalChat.contains("Lark: " + DEPARTED)))
                    throw new AssertionError("Missing author on replay after the guest left");
                System.out.println("[play] Lark absent from people, author and rendered name preserved after restart");
                shot.accept("hall-resumed");
                erase("Restart draft");
            }
            step("after");
            await(() -> messages.contains("Welcome back"));
            if (extended && !quoted) throw new AssertionError("No quote on Discord reply");
            send("After restart", extended ? 4 : 3);
            if (extended) {
                await(() -> messages.stream().anyMatch(text -> text.contains("<:wave:")));
                input.pressKey(InputConstants.KEY_T);
                game.waitTicks(12);
                if (!pinged || !game.computeOnClient(mc -> LocalChat.contains("Ready @Warden"))) throw new AssertionError("Missing role ping");
                shot.accept("hall-chat");
                if (!game.computeOnClient(mc -> LocalChat.underlined("@Warden"))) throw new AssertionError("The ping isn't marked, its message came before the roles");
                game.runOnClient(mc -> LocalChat.picture());
                game.waitTicks(14);
                await(LocalChat::pictureReady);
                shot.accept("hall-picture");
                input.pressKey(InputConstants.KEY_ESCAPE);
            }
            game.waitTicks(10);
            shot.accept("hall-reconnected");
            if (java.util.Collections.frequency(messages, "Welcome back") != 1) throw new AssertionError("Repeated message");
            if (extended && java.util.Collections.frequency(messages, DEPARTED) != 1) throw new AssertionError("Repeated guest replay");
            if (extended && ended != 1) throw new AssertionError("Guest expiry notice repeated");
            if (messages.contains("Guild only")) throw new AssertionError("Late guild text reached the guest");
            if (extended) {
                if (game.computeOnClient(mc -> Client.shown() instanceof ChatScreen)) input.pressKey(InputConstants.KEY_ESCAPE);
                input.setCursorPos(960, 540);
                game.runOnClient(mc -> LocalChat.home());
                game.waitTicks(16);
                await(() -> Stage.main().open() && "Home".equals(Stage.main().ui().title()) && !odyssey.ui.PictureProof.unlink(Stage.main().ui()));
                shot.accept("hall-linked");
                var screen = game.computeOnClient(mc -> Client.shown());
                step("unlink");
                access("unlinked");
                await(() -> Client.shown() == screen && !LocalChat.tabs().contains("Shop") && odyssey.ui.PictureProof.unlink(Stage.main().ui()));
                shot.accept("hall-unlinked");
                System.out.println("[play] role ping received, Home changed in place after unlink");
            }
            step("done");
        } catch (Exception failed) {
            throw new AssertionError(failed);
        } finally {
            try { watch.close(); } catch (Exception failed) { throw new AssertionError(failed); }
        }
    }
}
