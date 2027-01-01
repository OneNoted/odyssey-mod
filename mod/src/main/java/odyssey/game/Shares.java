package odyssey.game;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import odyssey.chat.Glyphs;
import odyssey.chat.ItemCard;
import odyssey.net.Wire.Item;

final class Shares {
    final List<Item> items = new ArrayList<>();
    final List<List<Glyphs.Run>> rows = new ArrayList<>();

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
                if (items.stream().noneMatch(i -> i.encoded().equals(reference))) add("wynncraft", reference, odyssey.platform.Client.stack(hover), null);
                return;
            }
        }
        for (var child : part.getSiblings()) nativeItem(child, body);
    }

    private void add(String kind, String code, ItemStack stack, String called) {
        List<Component> lines = Screen.getTooltipFromItem(Minecraft.getInstance(), stack);
        String name = called == null ? stack.getHoverName().getString() : called;
        if (name.isBlank() || name.length() > 128) return;
        int from = 0;
        while (from < lines.size() && !lines.get(from).getString().contains(name)) from++;
        if (from == lines.size()) from = 0;
        List<List<Glyphs.Run>> all = lines.stream().map(Shares::runs).toList();
        int color = all.isEmpty() ? 0xffffff : all.get(from).stream().filter(run -> name.startsWith(run.text()) || run.text().contains(name)).mapToInt(Glyphs.Run::color).findFirst().orElse(0xffffff);
        items.add(new Item(kind, code, name, color));
        int to = all.size();
        while (to > from + 1 && (all.get(to - 1).stream().allMatch(run -> run.text().isBlank() || run.font().endsWith(":space")) || all.get(to - 1).stream().anyMatch(run -> run.font().endsWith("tooltip/page")))) to--;
        if (!rows.isEmpty()) rows.add(List.of());
        rows.addAll(all.subList(from, to));
    }

    private static List<Glyphs.Run> runs(Component line) {
        List<Glyphs.Run> out = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        Style[] now = {Style.EMPTY};
        line.getVisualOrderText().accept((at, style, code) -> {
            if (!style.equals(now[0]) && !text.isEmpty()) {
                out.add(run(text.toString(), now[0]));
                text.setLength(0);
            }
            now[0] = style;
            text.appendCodePoint(code);
            return true;
        });
        if (!text.isEmpty()) out.add(run(text.toString(), now[0]));
        return out;
    }

    private static Glyphs.Run run(String text, Style style) {
        int color = style.getColor() == null ? 0xffffff : style.getColor().getValue();
        String font = style.getFont() instanceof FontDescription.Resource known ? known.id().toString() : "";
        return new Glyphs.Run(text, font, color, style.getShadowColor() == null ? 0xFF000000 | color >> 2 & 0x3f3f3f : style.getShadowColor(), style.isBold());
    }

    byte[] picture() throws IOException { return ItemCard.png(rows, new Glyphs(new Pack())); }

    private static final class Pack implements Glyphs.Files {
        @Override
        public List<InputStream> all(String space, String path) throws IOException {
            List<InputStream> out = new ArrayList<>();
            for (var file : Minecraft.getInstance().getResourceManager().getResourceStack(Identifier.fromNamespaceAndPath(space, path))) out.add(file.open());
            return out;
        }

        @Override
        public BufferedImage picture(InputStream file) throws IOException {
            try (NativeImage read = NativeImage.read(file)) {
                var out = new BufferedImage(read.getWidth(), read.getHeight(), BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < out.getHeight(); y++) for (int x = 0; x < out.getWidth(); x++) out.setRGB(x, y, read.getPixel(x, y));
                return out;
            }
        }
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
            var named = Arrays.stream(value.getClass().getMethods()).filter(way -> way.getName().equals("getName") && way.getParameterCount() == 0).findFirst();
            add("wynntils", matcher.group(), item, named.isEmpty() ? null : String.valueOf(named.get().invoke(value)));
        }
    }
}
