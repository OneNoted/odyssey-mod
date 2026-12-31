package odyssey.game;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import odyssey.Brand;
import odyssey.chat.Channel;
import odyssey.chat.Pings;
import odyssey.net.Lists;
import odyssey.net.Model;
import odyssey.platform.Canvas;
import odyssey.platform.Client;
import odyssey.settings.Settings;

public final class ChatBar {
    private static final Channel CHANNEL = new Channel();
    private static boolean probing, wrapped;
    private final odyssey.chat.ChannelView view = new odyssey.chat.ChannelView();
    private int index, caret = -1;

    static boolean selected() { return CHANNEL.selected(); }

    static int toggle() {
        if (!CHANNEL.selected()) {
            if (Chat.reading()) {
                Client.line(Component.literal("Just use /g here.").withColor(Brand.ACCENT));
                return 0;
            }
            probing = true;
            try { new ChatScreen("", false).handleChatInput("", false); }
            finally { probing = false; }
            if (!wrapped || Chat.connection() == null) {
                Client.line(Component.literal(Brand.NAME + " chat is unavailable here."));
                return 0;
            }
        }
        CHANNEL.select(!CHANNEL.selected());
        if (Settings.CHANNEL_SOUND.get()) Client.sound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME, 1.4f, .35f);
        if (!(Client.shown() instanceof ChatScreen)) Client.line(Component.literal(CHANNEL.selected() ? Brand.NAME + " chat" : "Game chat").withColor(Brand.ACCENT));
        return 1;
    }

    static void update(odyssey.net.Wire.News news) { CHANNEL.update(news); }
    static void refused(odyssey.net.Wire.Say say) { CHANNEL.refused(say); }

    public static void opened(EditBox input) {
        if (CHANNEL.selected() && Chat.reading()) {
            CHANNEL.select(false);
            gameChat();
        }
        String draft = CHANNEL.opened(input.getValue());
        if (draft != null) { input.setValue(draft); input.moveCursorToEnd(false); }
    }

    public static boolean guard(String text) { return CHANNEL.guard(text); }

    public static boolean intercept(String text) {
        if (probing) { wrapped = true; return true; }
        if (!CHANNEL.own(text)) return false;
        CHANNEL.send(text, Chat::send);
        return true;
    }

    public static void removed() { CHANNEL.edited(""); Pictures.clear(); }
    static boolean left(boolean enabled, boolean otherServer) { return CHANNEL.left(enabled, otherServer); }
    static void gameChat() { Client.line(Component.literal("Game chat").withColor(Brand.ACCENT)); }

    public final Canvas canvas = new Canvas();
    private List<Pings.Match> options = List.of();
    private String token = "";
    private Object source;
    private Model.Access owner;

    public void edit(String text) {
        CHANNEL.edited(text);
        String next = Pings.suffix(text);
        if (token.equals(next)) return;
        if (next.isEmpty() || token.isEmpty() || token.charAt(0) != next.charAt(0)) {
            source = null;
            owner = null;
        }
        token = next;
        var connection = Chat.connection();
        if (next.isEmpty() || connection == null || !connection.online() || !Settings.COMPLETE.get()) return;
        boolean roles = next.charAt(0) == '@';
        var access = Model.current().access();
        if (access == null || roles && access.guest()) return;
        if (owner == null) {
            owner = access;
            connection.list(roles ? Lists.Page.PINGS : Lists.Page.EMOJI, null, value -> {
                if (owner == access && !token.isEmpty() && roles == token.startsWith("@")) {
                    source = value;
                    update();
                }
            });
        }
        update();
    }

    private void update() {
        index = 0;
        caret = -1;
        options = Pings.matches(token, source);
    }

    private boolean open() {
        return owner != null && owner == Model.current().access() && !options.isEmpty() && Chat.connection() != null && Chat.connection().online();
    }

    public boolean key(EditBox input, int key) {
        if (Pictures.key(key)) return true;
        if ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) && CHANNEL.own(input.getValue())) {
            if (CHANNEL.send(input.getValue(), Chat::send)) {
                input.setValue("");
                Client.show(null);
            }
            return true;
        }
        if (!open()) return false;
        if (key == InputConstants.KEY_TAB && input.getCursorPosition() == input.getValue().length()) {
            input.setValue(input.getValue().substring(0, input.getValue().length() - token.length()) + options.get(index).replacement() + " ");
            input.moveCursorToEnd(false);
        } else if (key == InputConstants.KEY_DOWN || key == InputConstants.KEY_UP) index = Math.floorMod(index + (key == InputConstants.KEY_DOWN ? 1 : -1), options.size());
        else if (key == InputConstants.KEY_ESCAPE) owner = null;
        else return false;
        return true;
    }

    private int left, top, right;

    public void bounds(int left, int top, int right) {
        this.left = left;
        this.top = top;
        this.right = right;
    }

    public void draw(EditBox input) {
        if (Pictures.open()) {
            Pictures.draw(canvas);
            return;
        }
        boolean channel = CHANNEL.selected() && CHANNEL.own(input.getValue()), menu = open();
        if (channel || menu) {
            if (menu && caret < 0) caret = input.getScreenX(input.getValue().length());
            var window = Minecraft.getInstance().getWindow();
            var connection = Chat.connection();
            if (right <= left) bounds(input.getX() - 2, input.getY() - 2, input.getX() + input.getWidth() - 2);
            view.show(channel, CHANNEL.status(connection != null && connection.connected()), menu ? options : List.of(), index,
                window.getGuiScaledWidth(), window.getGuiScaledHeight(), left, right, top, input.getX(), caret);
            Stage stage = Stage.overlay();
            if (stage.ui().view() != view) stage.put(view);
            stage.draw(canvas);
        }
        Pictures.draw(canvas);
    }
}
