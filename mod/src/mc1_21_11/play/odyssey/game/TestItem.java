package odyssey.game;

import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;

final class TestItem {
    static net.minecraft.util.FormattedCharSequence content(Object row) { return ((net.minecraft.client.GuiMessage.Line) row).content(); }

    static HoverEvent hover(ItemStack item) { return new HoverEvent.ShowItem(item); }
}
