package odyssey.game;

import java.util.List;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import odyssey.Brand;
import odyssey.chat.Lines;
import odyssey.net.Wire;
import odyssey.ui.Color;
import odyssey.ui.Theme;

enum Note {
    SYSTEM("\ue020", 0x8fb2ff, 0x4f7df3),
    UPDATE("\ue021", 0x8be8a6, 0x3fb56b),
    TROUBLE("\ue022", 0xff9f8a, 0xe5533d),
    EVENT("\ue023", 0xcdb0ff, 0x8f66e8),
    GUEST("\ue024", 0xffd58a, 0xe0962f),
    LINK(Flags.FACE, 0xaeb4df, 0x6b78d6);

    private final int ink;
    private final Flags flag;
    private final Lines.Badge badge;

    Note(String mark, int light, int strong) {
        ink = light;
        flag = new Flags(Color.mix(0, strong, .45) & 0xffffff, light, mark, Brand.NAME);
        badge = new Lines.Badge(Brand.NAME, List.of(light, strong));
    }

    static Note of(Wire.Notice notice) { return notice.code().startsWith("event_") ? EVENT : notice.code().startsWith("guest_") ? GUEST : notice.code().endsWith("_invalid") ? TROUBLE : SYSTEM; }

    void say(String text) { say(text, null, null); }

    void say(String text, String button, ClickEvent click) {
        MutableComponent line = Component.empty().append(flag.flag()).append(Flags.badge(badge)).append(Component.literal(" " + text).withColor(Theme.TEXT & 0xffffff));
        if (button != null) line.append(Component.literal(" ")).append(Component.literal(button).withColor(ink).withStyle(style -> style.withUnderlined(true).withClickEvent(click)));
        Chat.note(line, flag);
    }
}
