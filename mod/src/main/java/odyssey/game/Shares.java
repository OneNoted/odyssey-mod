package odyssey.game;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;
import odyssey.chat.ItemCard.Row;
import odyssey.net.Wire.Item;

final class Shares {
    final List<Item> items = new ArrayList<>();
    final List<Row> rows = new ArrayList<>();

    static Shares read(Component packet, String text) {
        var shares = new Shares();
        try {
            if (FabricLoader.getInstance().isModLoaded("wynntils")) shares.encoded(text);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {}
        try {
            for (var part : packet.getSiblings().subList(5, packet.getSiblings().size())) shares.nativeItem(part, text);
        } catch (RuntimeException ignored) {}
        return shares;
    }

    private void nativeItem(Component part, String body) {
        if (items.size() >= 3) return;
        if (part.getStyle().getHoverEvent() instanceof HoverEvent.ShowItem hover) {
            String reference = part.getString().strip();
            if (!reference.isEmpty() && body.contains(reference)) {
                if (items.stream().noneMatch(i -> i.encoded().equals(reference))) add("wynncraft", reference, odyssey.platform.Client.stack(hover));
                return;
            }
        }
        for (var child : part.getSiblings()) nativeItem(child, body);
    }

    private void add(String kind, String code, ItemStack stack) {
        var name = stack.getHoverName();
        if (name.getString().isBlank() || name.getString().length() > 128) return;
        items.add(new Item(kind, code, name.getString(), color(name)));
        for (var line : Screen.getTooltipFromItem(Minecraft.getInstance(), stack)) {
            if (rows.size() >= 27) break;
            rows.add(new Row(line.getString(), color(line)));
        }
    }

    private static int color(Component line) {
        var rgb = line.getStyle().getColor();
        return rgb == null ? 0xffffff : rgb.getValue();
    }

    private void encoded(String text) throws ReflectiveOperationException {
        if (text.codePoints().noneMatch(c -> c >= 0xf0000)) return;
        Object codec = Class.forName("com.wynntils.core.components.Models").getField("ItemEncoding").get(null);
        var matcher = ((Pattern) codec.getClass().getMethod("getEncodedDataPattern").invoke(codec)).matcher(text);
        var buffer = Class.forName("com.wynntils.utils.EncodedByteBuffer");
        var type = Class.forName("com.wynntils.models.items.WynnItem");
        var stack = Class.forName("com.wynntils.models.items.FakeItemStack");
        while (items.size() < 3 && matcher.find()) {
            if (items.stream().anyMatch(i -> i.encoded().equals(matcher.group()))) continue;
            var bytes = buffer.getMethod("fromUtf16String", String.class).invoke(null, matcher.group("data"));
            var data = codec.getClass().getMethod("decodeItemWithTrustedName", buffer, String.class).invoke(codec, bytes, matcher.group("name"));
            if (Boolean.TRUE.equals(data.getClass().getMethod("hasError").invoke(data))) continue;
            var value = data.getClass().getMethod("getValue").invoke(data);
            ItemStack item;
            try { item = (ItemStack) stack.getConstructor(type, String.class).newInstance(value, "Chat"); }
            catch (NoSuchMethodException newer) {
                var source = Class.forName("com.wynntils.handlers.tooltip.type.ItemSourceType");
                item = (ItemStack) stack.getConstructor(type, source, String.class).newInstance(value, source.getField("ENCODED").get(null), "Chat");
            }
            add("wynntils", matcher.group(), item);
        }
    }
}
