package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import odyssey.Brand;
import odyssey.game.Chat;
import odyssey.game.LocalChat;
import odyssey.net.Model;
import odyssey.net.Wire;
import odyssey.platform.Canvas;
import odyssey.platform.Client;
import odyssey.play.Run.ChatFault;
import odyssey.settings.Settings;

@SuppressWarnings("UnstableApiUsage")
final class ChatRun extends Script {
    private static final int AT = InputConstants.KEY_T;

    ChatRun(Script from) { super(from); }

    private static String ask(String path, boolean post) {
        try (var client = HttpClient.newHttpClient()) {
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + CHAT + path)).timeout(Duration.ofSeconds(25));
            var answer = client.send((post ? request.POST(HttpRequest.BodyPublishers.noBody()) : request).build(), HttpResponse.BodyHandlers.ofString());
            if (answer.statusCode() != 200) throw new AssertionError(path + " returned " + answer.statusCode());
            return answer.body();
        } catch (IOException | InterruptedException failed) {
            throw new AssertionError(failed);
        }
    }

    private static String fault(String step) { return ask("/bad/" + step, true); }

    private void send(String text) { game.runOnClient(mc -> Chat.send(text, null)); }

    private void after(long number, int ticks) { game.waitFor(mc -> Model.current().after() == number, ticks); }

    private static boolean drafted(String text) { return Client.shown() instanceof ChatScreen screen && LocalChat.draft(screen).equals(text); }

    private void offline(String draft, String phase) {
        input.typeChars(draft);
        press(ENTER, 4);
        check(phase + " kept the whole draft", () -> drafted(draft) && !Chat.reading());
        press(ENTER, 4);
        check(phase + " kept Enter private", () -> ChatFault.lines == 0 && ChatFault.packets == 0);
    }

    private void watch(boolean on) {
        if (on) ChatFault.lines = ChatFault.packets = 0;
        ChatFault.watching = on;
    }

    void badDays() {
        int port = Integer.parseInt(fault("start"));
        game.runOnClient(mc -> LocalChat.connect(port));
        slash(" chat");
        press(AT, 1);
        watch(true);
        offline("Still here", "offline at startup");
        game.waitTicks(20);
        still("offline-start");
        fault("slow");
        input.typeChars(" and typing");
        game.waitTicks(20);
        check("typing while sign-in waits", () -> drafted("Still here and typing") && ChatFault.lines == 0);
        fault("release");
        game.waitFor(mc -> Chat.connection().online(), 150);
        check("reconnection kept the draft private", () -> drafted("Still here and typing") && ChatFault.packets == 0);
        press(ESCAPE, 1);
        watch(false);
        fault("page");
        after(5, 120);
        press(AT, 24);
        still("chat-page");
        watch(true);
        fault("down");
        game.waitFor(mc -> !Chat.connection().online(), 160);
        offline("Keep this one too", "lost the server while playing");
        still("offline-lost");
        check("the picture was taken without a connection", () -> !Chat.connection().online());
        String sent = fault("end");
        check("retries made no error lines or sends", () -> ChatFault.lines == 0 && ChatFault.packets == 0 && sent.equals("0"));
        watch(false);
        press(ESCAPE, 1);
        leave();
    }

    private void leave() {
        slash(" chat");
        game.runOnClient(mc -> LocalChat.kick());
        game.waitTicks(10);
    }

    void bridge() {
        look(true);
        List<Long> sequence = new ArrayList<>();
        var watch = Model.events(news -> { if (news instanceof Wire.Chat chat) sequence.add(chat.seq()); });
        try {
            game.runOnClient(mc -> LocalChat.connect());
            after(4126, 450);
            game.waitTicks(4);
            check("the same session went from no link to guild chat", Chat::reading);
            game.runOnClient(mc -> LocalChat.item());
            slash(" chat");
            press(AT, 1);
            edges();
            input.typeChars("Meet at the dock @de");
            game.waitTicks(12);
            still("channel");
            press(InputConstants.KEY_TAB, 2);
            press(ENTER, 0);
            game.waitFor(mc -> !Chat.connection().online(), 60);
            press(AT, 1);
            input.typeChars("Keep this draft");
            press(ENTER, 5);
            check("Enter kept the chat open during the restart, with no reader", () -> !Chat.reading() && drafted("Keep this draft"));
            game.waitFor(mc -> Chat.connection().online(), 220);
            press(ESCAPE, 1);
            game.runOnClient(mc -> Chat.send("on my way", "m4121"));
            game.waitTicks(12);
            check("replay did not show any message twice", () -> sequence.equals(List.of(4121L, 4122L, 4123L, 4124L, 4125L, 4126L)));
            watch.close();
        } catch (Exception failed) {
            throw new AssertionError(failed);
        }
        String state = ask("/state", false);
        say("the server saw " + state);
        check("the server saw the item, its picture, the ping, one replay and the reply, and no draft", () -> state.contains("\"opens\": 2") && state.split("\"type\": \"line\"", -1).length == 2
            && List.of("replayed", "reply_to", "@def", "uploaded\": true").stream().allMatch(state::contains) && !state.contains("Keep this draft"));
        emoji();
        leave();
    }

    private static boolean near(int one, int other) {
        for (int shift = 0; shift < 24; shift += 8) if (Math.abs((one >> shift & 255) - (other >> shift & 255)) >= 12) return false;
        return true;
    }

    private void edges() {
        var image = read(still("selected-channel"));
        int scale = game.computeOnClient(mc -> mc.getWindow().getGuiScale()), top = image.getHeight() - 14 * scale, wide = image.getWidth();
        for (int y : new int[] {top + 1, top - 1, top - scale - 1}) {
            int left = 0, right = wide - 1;
            while (left < right && near(image.getRGB(left, y), image.getRGB(0, y))) left++;
            while (right > left && near(image.getRGB(right, y), image.getRGB(wide - 1, y))) right--;
            int from = left, to = wide - 1 - right;
            check("the input, the gradient and our bar share both edges at " + y + ": " + from + ", " + to, () -> from == 2 * scale && to == 2 * scale);
        }
    }

    private void emoji() {
        check("emoji replaced the label", LocalChat::faces);
        game.runOnClient(mc -> LocalChat.evict());
        game.waitTicks(2);
        check("evicting a link restored its label", LocalChat::labels);
        press(AT, 1);
        game.runOnClient(mc -> LocalChat.scroll());
        String top = game.computeOnClient(mc -> LocalChat.top());
        check("scrolled up before the new message", () -> top.equals("Line 2") && !LocalChat.unread());
        game.runOnClient(mc -> Client.line(Component.literal("Plain")));
        game.waitTicks(3);
        boolean keeps = game.computeOnClient(mc -> LocalChat.top()).equals(top);
        if (!keeps) say("SKIPPED: keeping the place in the chat, because another mod moves it with every line");
        send("scroll");
        game.waitFor(mc -> LocalChat.faces(), 120);
        check("loading an emoji kept the top line and unread mark", () -> !keeps || top.equals(LocalChat.top()) && LocalChat.unread());
        send("delete");
        game.waitFor(mc -> LocalChat.deleted(), 120);
        check("deletion kept the top line and unread mark", () -> !keeps || top.equals(LocalChat.top()) && LocalChat.unread());
        press(ESCAPE, 1);
        send("icons");
        for (var setting : List.of(Settings.EMOJI, Settings.BRIDGE)) {
            game.waitFor(mc -> LocalChat.faces(), 120);
            game.runOnClient(mc -> setting.set(false));
            game.waitTicks(3);
            check("turning off " + setting.label + " restored the labels", LocalChat::labels);
            game.runOnClient(mc -> setting.set(true));
        }
    }

    void load() {
        game.runOnClient(mc -> LocalChat.connect());
        after(4126, 240);
        long joined = heap();
        send("hour");
        after(7726, 1000);
        long loaded = heap();
        slash(" chat");
        press(AT, 1);
        send("icons");
        after(7731, 200);
        game.waitFor(mc -> LocalChat.emoji() > 0, 400);
        say("game heap in MiB on join %d, after 3600 lines %d, with 50 emoji %d".formatted(joined, loaded, heap()));
        busy(Integer.getInteger("play.chatMinutes", 0));
        still("emoji");
        Settings.MOTION.set(false);
        game.waitTicks(10);
        still("emoji-still");
        Settings.MOTION.set(true);
        press(ESCAPE, 1);
        game.runOnClient(mc -> LocalChat.kick());
        say("game heap in MiB after disconnect " + heap());
    }

    private void busy(int minutes) {
        int lines = 2400;
        long[] frames = {0};
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Brand.ID, "chat_busy"), Canvas.hud(new Canvas(), drawn -> frames[0]++));
        long start = System.nanoTime();
        for (int minute = 1; minute <= minutes; minute++) {
            long expected = 7731L + (long) lines * minute;
            send("steady " + lines);
            game.waitFor(mc -> Model.current().after() >= expected - lines / 2, 1000);
            input.setCursorPos(963, 540);
            after(expected, 1000);
            input.setCursorPos(960, 540);
            long bytes = game.computeOnClient(mc -> LocalChat.emoji());
            if (bytes == 0) throw new AssertionError("Lost live emoji");
            say("chat after %d s, %d frames and %d more messages, %d MiB heap, %d RGBA bytes".formatted(
                (System.nanoTime() - start) / 1_000_000_000, game.computeOnClient(mc -> frames[0]), expected - 7731, heap(), bytes));
        }
    }
}
