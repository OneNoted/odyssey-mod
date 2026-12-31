package odyssey.game;

import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import odyssey.net.Bridge;
import odyssey.net.Server;
import odyssey.platform.Client;
import odyssey.platform.mixin.ChatComponentMixin;
import odyssey.play.mixin.ChatRows;

public final class LocalChat {
    private LocalChat() {}

    public static odyssey.ui.Ui.View level() { return new odyssey.level.LevelView(odyssey.level.Progress::current, Home.DOOR); }

    public static void clear() { Client.chat().clearMessages(true); }

    private static java.util.List<?> rows() { return ((ChatRows) Client.chat()).play$rows(); }

    public static int lines() { return rows().size(); }

    private static String rendered(Object row) {
        var text = new StringBuilder();
        TestItem.content(row).accept((index, style, value) -> {
            text.appendCodePoint(value);
            return true;
        });
        return text.toString();
    }

    public static boolean contains(String text) {
        return rows().stream().anyMatch(row -> rendered(row).contains(text));
    }

    public static boolean underlined(String text) {
        return rows().stream().anyMatch(row -> {
            var marked = new StringBuilder();
            TestItem.content(row).accept((at, style, point) -> {
                if (style.isUnderlined()) marked.appendCodePoint(point);
                return true;
            });
            return marked.toString().equals(text);
        });
    }

    public static String top() {
        var chat = Client.chat();
        return rendered(rows().get(((ChatComponentMixin) chat).odyssey$scroll() + chat.getLinesPerPage() - 1));
    }

    public static boolean unread() { return ((ChatComponentMixin) Client.chat()).odyssey$unread(); }
    public static boolean latest() { return ((ChatComponentMixin) Client.chat()).odyssey$scroll() == 0 && !unread(); }
    public static boolean deleted() { return rendered(rows().getFirst()).contains("Message deleted"); }

    public static void scroll() {
        var chat = Client.chat();
        for (int i = 0; i < chat.getLinesPerPage() + 8; i++) Client.line(Component.literal("Line " + i));
        chat.scrollChat(6);
    }

    public static void leaves() {
        try {
            var popup = Class.forName("com.seqwawa.seq.ui.unlock.UnlockPopup");
            var overlay = Class.forName("com.seqwawa.seq.ui.unlock.UnlockOverlay");
            var data = new com.google.gson.JsonObject();
            data.addProperty("leaf", 27);
            data.addProperty("detail", "Old Mill");
            data.addProperty("source", "war");
            var reward = popup.getMethod("fromEvent", String.class, data.getClass()).invoke(null, "leaf_earned", data);
            overlay.getMethod("enqueue", popup).invoke(overlay.getMethod("getInstance").invoke(null), reward);
        } catch (ReflectiveOperationException changed) { throw new AssertionError(changed); }
    }

    public static boolean once(String text) {
        return rows().stream().filter(row -> rendered(row).contains(text)).count() == 1;
    }

    public static void guild(String text) { guild(Component.literal(" " + text)); }

    public static boolean labels() { return contains(":wave:") && !faces(); }
    public static boolean faces() { return contains("■"); }

    public static void evict() {
        String wave = "<:wave:910000000000000055>";
        var row = new odyssey.net.Wire.Chat(1, "crowd", "discord", "guest", null, null, null, wave, null, null, null, null, null);
        Pictures.append(Component.empty(), wave.repeat(256), row, net.minecraft.network.chat.Style.EMPTY);
    }

    public static void kick() { Chat.close(); }

    public static void connect() { connect(58482); }

    public static java.util.Set<String> tabs() { return Commands.tabs().keySet(); }
    public static void show(String tab) { Stage.main().open(Commands.tabs().get(tab).get()); }
    public static void home() { Stage.main().open(Commands.tabs().get("Home").get()); }
    public static odyssey.net.Standing standing() { return Home.shown(); }
    public static boolean remembered() { return java.nio.file.Files.exists(Mod.FOLDERS.home()); }
    public static void settings() { Stage.main().open(Commands.settings()); }
    public static int shopPage() {
        try {
            Object view = Stage.main().ui().view();
            var page = view.getClass().getDeclaredField("page");
            page.setAccessible(true);
            return page.getInt(view);
        } catch (ReflectiveOperationException changed) { throw new AssertionError(changed); }
    }

    public static int frame() {
        try {
            var field = Pictures.class.getDeclaredField("large");
            field.setAccessible(true);
            Object large = field.get(null);
            var frame = large.getClass().getDeclaredMethod("frame");
            frame.setAccessible(true);
            return (int) frame.invoke(large);
        } catch (ReflectiveOperationException changed) { throw new AssertionError(changed); }
    }

    public static boolean large() { return Pictures.open(); }
    public static boolean pictureReady() { return Pictures.page() != null; }

    public static boolean caption(String expected) {
        return Pictures.page() != null && odyssey.ui.PictureProof.shows(Stage.overlay().ui(), expected);
    }

    public static String draft(net.minecraft.client.gui.screens.ChatScreen screen) {
        for (var child : screen.children()) if (child instanceof net.minecraft.client.gui.components.EditBox box) return box.getValue();
        return "";
    }

    public static void warm(net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext game) {
        game.runOnClient(mc -> home());
        game.waitTicks(30);
        game.runOnClient(mc -> odyssey.platform.Client.show(null));
        game.waitTicks(20);
    }

    public static void connect(int port) {
        var user = new Server.Player(UUID.fromString("b7a22000-0000-4000-8000-00000000000b"), "Brannoc", proof -> {
            if (!proof.matches("[0-9a-f]{40}")) throw new AssertionError("Invalid local proof");
        });
        Chat.bridge = new Bridge(new Server("http://127.0.0.1:" + port, true), user, net.minecraft.SharedConstants.getCurrentVersion().name());
    }

    public static boolean confirm() {
        return Chat.link(net.minecraft.network.chat.Style.EMPTY.withClickEvent(Chat.LINK));
    }

    public static void picture() {
        for (String id : java.util.List.of(odyssey.Brand.ID, "other")) {
            var key = new net.minecraft.network.chat.ClickEvent.Custom(net.minecraft.resources.Identifier.fromNamespaceAndPath(id, "picture/expired"), java.util.Optional.empty());
            if (Pictures.click(net.minecraft.network.chat.Style.EMPTY.withClickEvent(key)) != id.equals(odyssey.Brand.ID))
                throw new AssertionError("Wrong custom click owner");
        }
        try {
            var field = Pictures.class.getDeclaredField("links");
            field.setAccessible(true);
            var map = (java.util.LinkedHashMap<?, ?>) field.get(null);
            var click = (net.minecraft.network.chat.ClickEvent) map.lastEntry().getKey();
            var screen = (odyssey.play.mixin.ChatClick) odyssey.platform.Client.shown();
            var style = net.minecraft.network.chat.Style.EMPTY.withClickEvent(click);
            if (!screen.play$click(style, false) || !Pictures.escape() || !screen.play$click(style, false) || ReleaseRun.clicks != 0)
                throw new AssertionError("Picture click was swallowed or reached the server");
        } catch (ReflectiveOperationException failed) { throw new AssertionError(failed); }
    }

    public static void item() {
        var item = new ItemStack(Items.APPLE);
        var body = Component.literal(" [fruit]").withStyle(s -> s.withHoverEvent(TestItem.hover(item)));
        guild(body);
    }

    static void guild(Component body) {
        var line = Component.empty().withColor(5636095).append("\ue000").append(" ")
            .append(Component.literal("\ue001").append(Component.literal("\ue002").withColor(0))).append(" ")
            .append(Component.literal("Brannoc:").withColor(0x00aaaa)).append(body);
        var saved = line.copy();
        Minecraft.getInstance().getConnection().handleSystemChat(new ClientboundSystemChatPacket(line, false));
        if (!saved.equals(line)) throw new AssertionError("Packet changed");
    }
}
