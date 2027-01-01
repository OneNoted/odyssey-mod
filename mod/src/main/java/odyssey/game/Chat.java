package odyssey.game;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.BossEvent;
import odyssey.Brand;
import odyssey.chat.Directory;
import odyssey.chat.Events;
import odyssey.chat.Guild;
import odyssey.chat.Lines;
import odyssey.chat.Redactions;
import odyssey.level.Feats;
import odyssey.net.Asks;
import odyssey.net.Bridge;
import odyssey.net.Model;
import odyssey.net.Server;
import odyssey.net.Standing;
import odyssey.net.Wire;
import odyssey.platform.Client;
import odyssey.platform.mixin.ChatComponentMixin;
import odyssey.settings.Settings;
import odyssey.ui.Patience;

public final class Chat {
    private static final Redactions<MutableComponent> redactions = new Redactions<>((text, quote) -> {
        var own = Chat.visible.get(text);
        text.getSiblings().subList(own == null || own.quote == null ? 1 : 2, text.getSiblings().size()).clear();
        text.append(Component.literal(quote ? "Message unavailable\n" : "Message deleted").withColor(Lines.QUOTE));
    });
    private record Own(Flags flag, Component quote) {}
    private static final java.util.LinkedHashMap<String, Component> lines = new java.util.LinkedHashMap<>();
    private static final java.util.IdentityHashMap<Component, Own> visible = new java.util.IdentityHashMap<>();
    private static FormattedText last;
    private static Directory names;
    private static ServerData address;
    private static final Feats FEATS = new Feats();
    private static int ticks;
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
            if (ticks++ % 10 == 0) for (Object boss : Client.bosses()) if (boss instanceof BossEvent bar) FEATS.boss(bar.getName().getString(), System.nanoTime());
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
        last = null;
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
                    shares.items.isEmpty() ? null : shares.items), shares.rows.isEmpty() ? null : shares::picture);
            }
        } catch (RuntimeException problem) { warn(); }
    }

    public static void feat(Component line) {
        if (!Minecraft.getInstance().isSameThread() || bridge == null) return;
        try {
            StringBuilder names = new StringBuilder();
            for (Component part : Client.flat(line)) if (part.getStyle().getInsertion() != null) names.append(part.getStyle().getInsertion()).append(' ');
            String what = FEATS.chat(line.getString(), names.toString(), Minecraft.getInstance().getUser().getName(), System.nanoTime());
            if (what != null && Model.current().me() != null) bridge.submit(Asks.finish(what));
        } catch (RuntimeException problem) { warn(); }
    }

    public static boolean flagged(Component line) {
        if (visible.containsKey(line)) return true;
        while (line.getContents() instanceof PlainTextContents words && words.text().isEmpty() && !line.getSiblings().isEmpty()) line = line.getSiblings().getFirst();
        return line.getContents() instanceof PlainTextContents words && (words.text().startsWith(Events.BADGE) || words.text().startsWith(Events.BAR));
    }

    private static Component dress(List<Component> parts) {
        StringBuilder all = new StringBuilder();
        Style name = null;
        for (Component part : parts) all.append(part.getString());
        int[] at = Guild.head(all.toString());
        var ink = parts.getFirst().getStyle().getColor();
        if (at == null || ink == null || !Guild.aqua(ink.getValue())) return null;
        int start = 0;
        for (Component part : parts) {
            if (start <= at[2]) name = part.getStyle();
            start += part.getString().length();
        }
        String shown = all.substring(at[2], at[3]);
        var found = Model.current().named(Guild.user(shown, name.getHoverEvent() instanceof HoverEvent.ShowText hover ? hover.value().getString() : null));
        var colors = found == null ? List.<Integer>of() : Lines.nameColors(found.role());
        if (colors.isEmpty()) return null;
        var out = Component.empty();
        cut(out, parts, 0, at[0]);
        out.append(Flags.badge(new Lines.Badge(found.role().label(), colors)));
        cut(out, parts, at[1], at[2]);
        paint(out, shown, colors, name);
        cut(out, parts, at[3], Integer.MAX_VALUE);
        return out;
    }

    private static void cut(MutableComponent out, List<Component> parts, int from, int to) {
        int start = 0;
        for (Component part : parts) {
            String text = part.getString();
            int first = Math.max(from - start, 0), end = Math.min(to - start, text.length());
            if (first == 0 && end == text.length()) out.append(part);
            else if (first < end) out.append(Component.literal(text.substring(first, end)).setStyle(part.getStyle()));
            start += text.length();
        }
    }

    private static void paint(MutableComponent out, String text, List<Integer> colors, Style base) {
        Lines.gradient(text, colors, (glyph, color) -> out.append(Component.literal(glyph).setStyle(NameColors.style(base, color))));
    }

    public static List<FormattedCharSequence> lines(FormattedText stored, int width, Font font, Function<FormattedText, List<FormattedCharSequence>> wrap) {
        FormattedText text = draw(stored);
        last = stored;
        Own own = stored instanceof Component ? visible.get(stored) : null;
        if (own == null || !(text instanceof Component body)) return wrap.apply(text);
        try {
            return rows(own, body, width, font);
        } catch (RuntimeException problem) { warn(); return wrap.apply(text); }
    }

    private static List<FormattedCharSequence> rows(Own own, Component body, int width, Font font) {
        List<FormattedCharSequence> out = new ArrayList<>();
        StringSplitter splitter = font.getSplitter();
        if (own.quote != null) {
            body = body.copy();
            body.getSiblings().removeFirst();
            var rows = splitter.splitLines(own.quote, width - font.width("…"), Style.EMPTY);
            boolean whole = rows.size() < 2 || rows.size() == 2 && font.width(rows.getLast()) == 0;
            out.add(Language.getInstance().getVisualOrder(whole ? rows.getFirst() : FormattedText.composite(rows.getFirst(), FormattedText.of("…", Style.EMPTY.withColor(Lines.QUOTE)))));
        }
        Component bar = own.flag.bar();
        var rows = splitter.splitLines(body, width, Style.EMPTY);
        if (rows.size() > 1) rows = splitter.splitLines(body, width - font.width(bar), Style.EMPTY);
        for (int i = 0; i < rows.size(); i++) {
            var row = Language.getInstance().getVisualOrder(rows.get(i));
            out.add(i == 0 ? row : FormattedCharSequence.composite(bar.getVisualOrderText(), row));
        }
        return out;
    }

    public static FormattedText draw(FormattedText original) {
        if (!(original instanceof Component component)) return original;
        try {
            if (visible.containsKey(component)) return Emoji.draw(component);
            if (!Settings.ROLE_COLORS.get() || !reading() || !flagged(component)) return original;
            Component dressed = dress(Client.flat(component));
            return dressed == null ? original : dressed;
        } catch (RuntimeException problem) { warn(); return original; }
    }

    static int reply(String id, String text) {
        if (Lines.reply(id) != null && send(text, id)) return 1;
        Note.TROUBLE.say("That reply didn't send");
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

    static final Patience PATIENCE = new Patience();
    static final ClickEvent LINK = new ClickEvent.Custom(net.minecraft.resources.Identifier.fromNamespaceAndPath(Brand.ID, "link"), java.util.Optional.empty());

    public static boolean link(Style style) {
        if (style == null) return false;
        if (style.getClickEvent() == Reports.OPEN) {
            Reports.open("");
            return true;
        }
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
            Note.TROUBLE.say("Not sure that got through, your text is saved");
        }
        if (frame instanceof Model.Access) Reports.offer();
        if (frame instanceof Model.Access access && Lines.discord(access) != null) Note.LINK.say("Run /link in Discord", "Open Discord", LINK);
        if (frame instanceof Wire.Ack ack && !ack.ok() && !Home.answered(ack)) {
            String message = Lines.refusal(request, ack.reason());
            if (message != null) Note.TROUBLE.say(PATIENCE.answer(ack.reason(), message));
            if (request instanceof Wire.Say say) ChatBar.refused(say);
        }
        if (frame instanceof Wire.Notice notice) Note.of(notice).say(Lines.clean(notice.text()));
        if (frame instanceof Wire.Gone gone) {
            Pictures.remove(gone.id());
            redactions.remove(gone.id());
            refresh();
        }
        if (!(frame instanceof Wire.Chat chat) || !Settings.VISIBLE.get() || redactions.missing(chat.id())) return;
        if (!java.util.Objects.equals(chat.from(), Model.current().access().person())) Sounds.mention(chat.text(), Boolean.TRUE.equals(chat.ping()));
        Flags flag = Flags.of(chat);
        var before = last instanceof Component ? visible.get(last) : null;
        var line = Component.empty();
        MutableComponent quote = null;
        if (chat.reply() != null) {
            quote = Component.empty().append(flag.arrow());
            String face = Lines.face(chat.reply());
            if (face != null || chat.reply().from() != null) quote.append(Flags.face(face));
            for (Lines.Span span : Lines.quote(chat.reply())) write(quote, span);
            line.append(quote.append("\n"));
            redactions.watch(chat.reply().id(), quote, true);
        }
        boolean goesOn = quote == null && before != null && before.flag.equals(flag);
        line.append(goesOn ? flag.bar() : flag.flag());
        var badge = Lines.badge(chat);
        if (badge != null) line.append(Flags.badge(badge)).append(" ");
        var spans = Lines.chat(chat);
        write(line, spans.getFirst());
        Pictures.append(line, spans.getLast().text(), chat, Style.EMPTY.withColor(spans.getLast().color()));
        redactions.watch(chat.id(), line, false);
        own(chat.id(), line, new Own(flag, quote));
    }

    static void note(Component line, Flags flag) { own(UUID.randomUUID().toString(), line, new Own(flag, null)); }

    private static void own(String id, Component line, Own own) {
        visible.remove(lines.put(id, line));
        visible.put(line, own);
        if (lines.size() > 128) visible.remove(lines.pollFirstEntry().getValue());
        Client.line(line);
    }

    private static void write(MutableComponent out, Lines.Span span) {
        String reply = Lines.reply(span.reply());
        Style style = Style.EMPTY.withColor(span.color());
        if (reply != null) style = style.withClickEvent(new ClickEvent.SuggestCommand(reply));
        if (span.gradient() == null) out.append(Component.literal(span.text()).setStyle(style));
        else paint(out, span.text(), span.gradient(), style);
    }
}
