package odyssey.game;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import odyssey.Brand;
import odyssey.chat.Events;
import odyssey.chat.Film;
import odyssey.level.LevelView;
import odyssey.level.Progress;
import odyssey.net.Bridge;
import odyssey.net.Server;
import odyssey.net.Standing;
import odyssey.net.Wire;
import odyssey.platform.Client;
import odyssey.platform.mixin.ChatComponentMixin;
import odyssey.play.Secret;
import odyssey.play.mixin.ChatClick;
import odyssey.play.mixin.ChatRows;
import odyssey.ui.Ui;

public final class LocalChat {
    private static final String[] RANK = {"\ue060\udaff\udfff\ue032\udaff\udfff\ue037\udaff\udfff\ue038\udaff\udfff\ue034\udaff\udfff\ue035\udaff\udfff\ue062\udaff\udfe2", "\ue002\ue007\ue008\ue004\ue005\udb00\udc02"};

    private LocalChat() {}

    public static void connect() { connect(58482); }

    public static void connect(int port) {
        var user = new Server.Player(UUID.fromString("b7a22000-0000-4000-8000-00000000000b"), "Brannoc", proof -> {
            if (!proof.matches("[0-9a-f]{40}")) throw new AssertionError("Invalid local proof");
        });
        Chat.bridge = new Bridge(new Server("http://127.0.0.1:" + port, true), user, SharedConstants.getCurrentVersion().name());
    }

    public static boolean separate() { return ChatBar.selected(); }
    public static void kick() { Chat.close(); }

    public static Ui.View level() { return new LevelView(Progress::current, Home.DOOR); }
    public static Set<String> tabs() { return Commands.tabs().keySet(); }
    public static void show(String tab) { Stage.main().open(Commands.tabs().get(tab).get()); }
    public static Standing standing() { return Home.shown(); }
    public static boolean remembered() { return java.nio.file.Files.exists(Mod.FOLDERS.home()); }

    public static int shopPage() {
        Object view = Stage.main().ui().view();
        return (int) Secret.get(view.getClass(), view, "page");
    }

    private static List<?> rows() { return ((ChatRows) Client.chat()).play$rows(); }
    public static int lines() { return rows().size(); }

    private static String rendered(Object row, boolean marked) {
        var text = new StringBuilder();
        TestItem.content(row).accept((index, style, value) -> {
            if (!marked || style.isUnderlined()) text.appendCodePoint(value);
            return true;
        });
        return text.toString();
    }

    public static boolean contains(String text) { return rows().stream().anyMatch(row -> rendered(row, false).contains(text)); }
    public static boolean barred(String words) { return rows().stream().map(row -> rendered(row, false)).anyMatch(row -> row.contains("\ue001\ue016") && row.contains(words)); }
    public static boolean deleted() { return rendered(rows().getFirst(), false).contains("Message deleted"); }
    public static boolean faces() { return contains("■"); }
    public static boolean labels() { return contains(":wave:") && !faces(); }
    public static boolean unread() { return ((ChatComponentMixin) Client.chat()).odyssey$unread(); }

    public static String top() {
        var chat = Client.chat();
        return rendered(rows().get(((ChatComponentMixin) chat).odyssey$scroll() + chat.getLinesPerPage() - 1), false);
    }

    public static void scroll() {
        var chat = Client.chat();
        for (int i = 0; i < chat.getLinesPerPage() + 8; i++) Client.line(Component.literal("Line " + i));
        chat.scrollChat(6);
    }

    public static void evict() {
        String wave = "<:wave:910000000000000055>";
        var row = new Wire.Chat(1, "crowd", "discord", "guest", null, null, null, wave, null, null, null, null, null, null, null);
        Pictures.append(Component.empty(), wave.repeat(256), row, Style.EMPTY);
    }

    public static long emoji() {
        long bytes = 0;
        int count = 0;
        for (var entry : ((Map<?, ?>) Secret.get(Emoji.class, null, "icons")).entrySet()) {
            Object icon = entry.getValue();
            if (icon == null || !entry.getKey().toString().endsWith(".gif")) continue;
            var film = (Film.Timing) Secret.get(icon.getClass(), icon, "timing");
            if (film.ends().length != 12) throw new AssertionError("Animation truncated");
            bytes += 4L * film.width() * film.height() * film.columns() * film.rows();
            count++;
        }
        return count == 50 ? bytes : 0;
    }

    public static String draft(ChatScreen screen) {
        for (var child : screen.children()) if (child instanceof EditBox box) return box.getValue();
        return "";
    }

    public static boolean large() { return Pictures.open(); }
    public static int frame() {
        Object large = Secret.get(Pictures.class, null, "large");
        return (int) Secret.call(large.getClass(), large, "frame");
    }

    public static void picture() {
        for (String id : List.of(Brand.ID, "other")) {
            var key = new ClickEvent.Custom(Identifier.fromNamespaceAndPath(id, "picture/expired"), Optional.empty());
            if (Pictures.click(Style.EMPTY.withClickEvent(key)) != id.equals(Brand.ID)) throw new AssertionError("Wrong custom click owner");
        }
        var links = (LinkedHashMap<?, ?>) Secret.get(Pictures.class, null, "links");
        var style = Style.EMPTY.withClickEvent((ClickEvent) links.lastEntry().getKey());
        var screen = (ChatClick) Client.shown();
        if (!screen.play$click(style, false) || !Pictures.escape() || !screen.play$click(style, false) || ReleaseRun.clicks != 0)
            throw new AssertionError("Picture click was swallowed or reached the server");
    }

    public static void item() { guild(Component.literal(" [fruit]").withStyle(style -> style.withHoverEvent(TestItem.hover(new ItemStack(Items.APPLE))))); }

    public static void said(String text) { guild(Component.literal(" " + text)); }

    public static void notes() {
        Note.SYSTEM.say("Role colors: On");
        Note.UPDATE.say(Brand.NAME + " updated to 1.0.5.");
        Note.UPDATE.say(Brand.NAME + " 1.0.6 is available.", "Install on quit", Chat.LINK);
        Note.EVENT.say("Boat race is cancelled: The server is down, so we try again tomorrow at the same time with everybody who signed up.");
        Note.GUEST.say("Your visit ends tomorrow.");
        Note.LINK.say("Run /link in Discord.", "Open Discord", Chat.LINK);
        Note.TROUBLE.say("Your message may not have arrived. Your text is saved.");
    }

    public static void system(String text) { Minecraft.getInstance().getConnection().handleSystemChat(new ClientboundSystemChatPacket(Component.literal(text), false)); }

    static void guild(Component body) {
        var line = Component.empty().withColor(0x55ffff).append(Component.literal(Events.BADGE).withStyle(style -> style.withFont(new net.minecraft.network.chat.FontDescription.Resource(Identifier.withDefaultNamespace("chat/prefix"))))).append(" ").append(Component.literal(RANK[0]).append(Component.literal(RANK[1]).withColor(0))).append(" ")
            .append(Component.literal("Brannoc:").withColor(0x00aaaa)).append(body);
        var saved = line.copy();
        Minecraft.getInstance().getConnection().handleSystemChat(new ClientboundSystemChatPacket(line, false));
        if (!saved.equals(line)) throw new AssertionError("Packet changed");
    }
}
