package odyssey.game;

import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import odyssey.Brand;
import odyssey.chat.Directory;
import odyssey.chat.Events;
import odyssey.chat.Guild;
import odyssey.chat.Lines;
import odyssey.chat.Redactions;
import odyssey.net.Bridge;
import odyssey.net.Model;
import odyssey.net.Server;
import odyssey.net.Standing;
import odyssey.net.Wire;
import odyssey.platform.Client;
import odyssey.platform.mixin.ChatComponentMixin;
import odyssey.settings.Settings;

public final class Chat {
    private static final Redactions<MutableComponent> redactions = new Redactions<>((text, quote) -> {
        text.getSiblings().clear();
        text.append(Component.literal(quote ? "↳ Message unavailable\n" : "Message deleted").withColor(Lines.QUOTE));
    });
    private static final java.util.LinkedHashMap<String, Component> lines = new java.util.LinkedHashMap<>();
    private static final java.util.IdentityHashMap<Component, Boolean> visible = new java.util.IdentityHashMap<>();
    private static Directory names;
    private static ServerData address;
    static volatile Bridge bridge;
    public static Bridge connection() { return bridge; }
    private static boolean failed, enabled, announce, rewrap;
    private static Standing.State state = new Standing.State(Standing.AWAY);
    public static Standing standing() { return state.standing(); }
    public static long since() { return state.since(); }

    private Chat() {}

    static void tick(Minecraft mc) {
        ServerData current = mc.getCurrentServer();
        if (address != current || enabled != Settings.BRIDGE.get()) {
            close();
            enabled = Settings.BRIDGE.get();
            address = current;
            boolean home = current != null && Bridge.eligible(current.ip);
            if (ChatBar.left(enabled, current != null && !home)) announce = true;
            if (enabled && home) connect(mc);
        }
        if (announce && mc.player != null) {
            announce = false;
            ChatBar.gameChat();
        }
        if (bridge != null) {
            state = bridge.state();
            if (names != null && !names.matches(bridge.grant())) names = null;
            bridge.tick(mc.player != null && mc.level != null, Chat::show);
            Emoji.tick();
        } else {
            Standing idle = enabled ? Standing.AWAY : Standing.OFF;
            if (state.standing() != idle) state = new Standing.State(idle);
        }
        if (rewrap) {
            rewrap = false;
            if (mc.level != null && mc.player != null) refreshChat();
        }
    }

    private static void connect(Minecraft mc) {
        var user = mc.getUser();
        var player = new Server.Player(user.getProfileId(), user.getName(), proof -> {
            try { mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), proof); }
            catch (com.mojang.authlib.exceptions.InvalidCredentialsException expired) { throw Server.invalidSession(); }
        });
        bridge = new Bridge(new Server(), player, net.minecraft.SharedConstants.getCurrentVersion().name(), Health.LOG::info);
    }

    private static void refreshChat() {
        var chat = Client.chat();
        if (!(chat instanceof ChatComponentMixin scroll) || scroll.odyssey$scroll() == 0) {
            chat.rescaleChat();
            return;
        }
        int position = scroll.odyssey$scroll();
        boolean unread = scroll.odyssey$unread();
        chat.rescaleChat();
        chat.scrollChat(position);
        if (unread && scroll.odyssey$scroll() > 0) scroll.odyssey$unread(true);
    }

    static void refresh() { rewrap = true; }
    static boolean retained(String id) { return lines.containsKey(id); }

    static void close() {
        if (bridge != null) { bridge.close(); Model.reset(); Pictures.close(); Home.dropped(); }
        ChatBar.update(null);
        names = null;
        redactions.clear();
        lines.clear();
        visible.clear();
        NameColors.clear();
        bridge = null;
    }

    private static Guild.Part part(Component component) {
        if (!(component.getContents() instanceof PlainTextContents literal)) return null;
        Style style = component.getStyle();
        var children = new ArrayList<Guild.Part>();
        for (Component sibling : component.getSiblings()) {
            Guild.Part child = part(sibling);
            if (child == null) return null;
            children.add(child);
        }
        return new Guild.Part(literal.text(), style.getColor() == null ? -1 : style.getColor().getValue(),
            style.getHoverEvent() instanceof HoverEvent.ShowText hover ? hover.value().getString() : null, style.getInsertion(), children);
    }

    public static boolean reading() { Bridge current = bridge; return current != null && current.grant() != null; }

    public static void packet(Component component) {
        if (!Minecraft.getInstance().isSameThread() || !reading()) return;
        var relay = bridge.grant();
        if (relay == null) return;
        if (names == null || !names.matches(relay)) names = new Directory(relay);
        try {
            var root = part(component);
            Guild line = root == null ? null : Guild.parse(root);
            if (root != null && line == null) {
                var event = Events.parse(root, Minecraft.getInstance().getUser().getName(), name -> names.resolve(name, System.nanoTime()));
                if (event != null && event.departure()) bridge.leave();
                else if (event != null && Settings.EVENTS.get()) bridge.submit(new Wire.Event(UUID.randomUUID().toString(), relay.grant(), event.fields(), event.actor()));
            }
            if (line != null && relay.roster().contains(line.username())) {
                names.learn(line, System.nanoTime());
                if (!line.username().equalsIgnoreCase(Minecraft.getInstance().getUser().getName())) Sounds.mention(line.body(), false);
                Shares shares = Settings.ITEMS.get() ? Shares.read(component, line.body()) : new Shares();
                bridge.line(new Wire.Line(UUID.randomUUID().toString(), relay.grant(), line.username(), line.body(),
                    shares.items.isEmpty() ? null : shares.items), shares.rows);
            }
        } catch (RuntimeException problem) { warn(); }
    }

    public static FormattedText draw(FormattedText original) {
        if (!(original instanceof Component component)) return original;
        try {
            var own = visible.get(component);
            if (own != null) return Emoji.draw(component);
            if (!Settings.ROLE_COLORS.get() || !reading() || component.getSiblings().size() < 6) return original;
            var root = part(component);
            Guild line = root == null ? null : Guild.parse(root);
            if (line == null) return original;
            var found = Model.current().named(line.username());
            if (found == null || found.role() == null || found.role().colors().isEmpty()) return original;
            var copy = component.copy();
            var name = copy.getSiblings().get(4);
            var nick = name.getSiblings().isEmpty() ? name : name.getSiblings().getFirst();
            var colored = Component.empty().setStyle(name.getStyle());
            Lines.gradient(line.visible(), Lines.nameColors(found.role()), (glyph, color) ->
                colored.append(Component.literal(glyph).setStyle(NameColors.style(nick.getStyle(), color))));
            colored.append(name.getSiblings().isEmpty() ? Component.literal(":") : name.getSiblings().getLast());
            copy.getSiblings().set(4, colored);
            return copy;
        } catch (RuntimeException problem) { warn(); return original; }
    }

    static int reply(String id, String text) {
        if (Lines.reply(id) != null && send(text, id)) return 1;
        Client.line(Component.literal("Could not send this reply."));
        return 0;
    }

    public static boolean send(String text, String reply) {
        if (bridge == null || !bridge.online() || text.isBlank() || text.codePointCount(0, text.length()) > 400) return false;
        return bridge.submit(new Wire.Say(UUID.randomUUID().toString(), text, reply));
    }

    private static void warn() {
        if (!failed) Health.LOG.warn("Could not read a chat line");
        failed = true;
    }

    static final ClickEvent LINK = new ClickEvent.Custom(net.minecraft.resources.Identifier.fromNamespaceAndPath(Brand.ID, "link"), java.util.Optional.empty());

    public static boolean link(Style style) {
        if (style == null) return false;
        if (style.getClickEvent() != LINK) return Updates.click(style.getClickEvent());
        discord(Client.shown());
        return true;
    }

    static void discord(net.minecraft.client.gui.screens.Screen back) {
        var url = Lines.discord(Model.current().access());
        if (url != null) net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(back, url, false);
    }

    private static void show(Bridge.Delivery delivery) {
        var frame = delivery.news();
        var request = delivery.request();
        ChatBar.update(frame);
        if (!delivery.drafts().isEmpty()) {
            delivery.drafts().forEach(ChatBar::refused);
            Client.line(Component.literal("Couldn’t confirm delivery. Your text is saved.").withColor(Brand.ACCENT));
        }
        if (frame instanceof Model.Access access && Lines.discord(access) != null)
            Client.line(Component.literal("Run /link in Discord  ").append(Component.literal("[Open Discord]").withColor(Brand.ACCENT)
                .withStyle(s -> s.withClickEvent(LINK))));
        if (frame instanceof Wire.Ack ack && !ack.ok() && !Home.answered(ack)) {
            String message = Lines.refusal(request, ack.reason());
            if (message != null) Client.line(Component.literal(message).withColor(Brand.ACCENT));
            if (request instanceof Wire.Say say) ChatBar.refused(say);
        }
        if (frame instanceof Wire.Notice failure) Client.line(Component.literal(Brand.NAME + " · " + Lines.clean(failure.text())).withColor(Brand.ACCENT));
        if (frame instanceof Wire.Gone gone) {
            Pictures.remove(gone.id());
            redactions.remove(gone.id());
            refresh();
        }
        if (!(frame instanceof Wire.Chat chat) || !Settings.VISIBLE.get() || redactions.missing(chat.id())) return;
        if (!java.util.Objects.equals(chat.from(), Model.current().access().person())) Sounds.mention(chat.text(), Boolean.TRUE.equals(chat.ping()));
        var line = Component.empty();
        for (Lines.Span span : Lines.chat(chat)) {
            Style style = Style.EMPTY.withColor(span.color());
            if (span.hint() != null) style = style.withHoverEvent(new HoverEvent.ShowText(Component.literal(span.hint())));
            String reply = Lines.reply(span.reply());
            if (reply != null) style = style.withClickEvent(new ClickEvent.SuggestCommand(reply));
            if (span.gradient() != null) {
                var base = style;
                Lines.gradient(span.text(), span.gradient(), (glyph, color) ->
                    line.append(Component.literal(glyph).setStyle(NameColors.style(base, color))));
            } else if (span.reply() == null && span.text().startsWith(": ")) Pictures.append(line, span.text(), chat, style);
            else if (chat.reply() != null && line.getSiblings().isEmpty()) {
                var quote = Component.empty().append(Component.literal(span.text()).setStyle(style));
                redactions.watch(chat.reply().id(), quote, true);
                line.append(quote);
            } else line.append(Component.literal(span.text()).setStyle(style));
        }
        redactions.watch(chat.id(), line, false);
        visible.remove(lines.put(chat.id(), line));
        visible.put(line, true);
        if (lines.size() > 128) visible.remove(lines.pollFirstEntry().getValue());
        Client.line(line);
    }
}
