package odyssey.game;

import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ResolvableProfile;
import odyssey.Brand;
import odyssey.chat.Lines;
import odyssey.net.Wire;
import odyssey.platform.Client;
import odyssey.ui.Color;

record Flags(int cloth, int ink, String mark, String hint) {
    static final String FACE = "\ue003";
    private static final FontDescription FONT = new FontDescription.Resource(Identifier.fromNamespaceAndPath(Brand.ID, "chat"));
    private static final Flags DISCORD = new Flags(0x454e8f, 0xaeb4df, FACE, "Discord"), OWN = new Flags(Color.mix(0, Brand.MAIN, .55) & 0xffffff, Brand.ACCENT, Brand.NAME, Brand.NAME);
    private static final String INITIALS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789", HALF = "\ue004\ue011", PULL = Client.EDGE == 4 ? "\ue013" : "\ue019", BACK = Client.EDGE == 4 ? "" : "\ue019";
    private static final int CELL = 6, STEP = 2, LABEL = 0x1f2126, LONGEST = 16;

    static Flags of(Wire.Chat chat) {
        return switch (chat.source()) {
            case "discord" -> DISCORD;
            case "guild" -> new Flags(0x24484d, Lines.AQUA, chat.tag() == null ? "G" : chat.tag(), chat.tag() == null ? "Guild chat" : chat.tag() + " guild chat");
            default -> OWN;
        };
    }

    private static MutableComponent ink(String text, int color) { return Component.literal(text).setStyle(Style.EMPTY.withFont(FONT).withColor(color)); }
    private static MutableComponent flat(String text, int color) { return ink(text, color).withStyle(Style::withoutShadow); }

    Component flag() {
        char first = (mark + " ").charAt(0);
        int letter = INITIALS.indexOf(Character.toUpperCase(first));
        String drawn = first >= 0xe000 ? first + "\ue014" : letter < 0 ? "\ue018" : (char) (0xe100 + letter) + "\ue015";
        return ink(PULL + "\ue000\ue017", cloth).append(flat(drawn + BACK, ink)).withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(Component.literal(hint))));
    }

    Component bar() { return flat(PULL + "\ue001\ue016" + BACK, cloth); }

    Component arrow() { return flat(PULL + "\ue001\ue002\ue012" + BACK, cloth); }

    static Component face(String account) {
        return Component.empty().append(account == null ? ink(FACE, DISCORD.ink) : Component.object(new PlayerSprite(ResolvableProfile.createUnresolved(UUID.fromString(account)), true))).append(ink("\ue012", 0));
    }

    static MutableComponent badge(Lines.Badge badge) {
        int[] label = badge.label().toUpperCase(java.util.Locale.ROOT).codePoints().limit(LONGEST).toArray();
        List<Integer> colors = badge.colors();
        int wide = label.length * CELL;
        MutableComponent out = Component.empty().append(edge("\ue010\u2064", colors, 0));
        for (int i = 0; i < label.length; i++) {
            if (colors.size() == 1) out.append(edge("\ue00f", colors, 0));
            else {
                for (int x = 0; x < CELL; x += STEP) out.append(Component.literal(HALF).setStyle(NameColors.style(Style.EMPTY.withFont(FONT), new Lines.Shade(colors, (i * CELL + x) / (double) wide))));
                out.append(ink("\ue010", 0));
            }
            int glyph = label[i] >= 'A' && label[i] <= 'Z' ? 0xe040 + label[i] - 'A' : label[i] >= '0' && label[i] <= '9' ? 0xe060 + label[i] - '0' : 0;
            if (glyph != 0) out.append(Component.literal("\ue012" + (char) glyph).setStyle(Style.EMPTY.withColor(LABEL).withoutShadow()));
        }
        return out.append(edge("\ue011\u2064", colors, 1));
    }

    private static Component edge(String text, List<Integer> colors, double at) { return Component.literal(text).setStyle(NameColors.style(Style.EMPTY, new Lines.Shade(colors, at))); }
}
