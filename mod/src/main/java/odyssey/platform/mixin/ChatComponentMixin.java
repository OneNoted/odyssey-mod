package odyssey.platform.mixin;

import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChatComponent.class)
public interface ChatComponentMixin {
    @Accessor("chatScrollbarPos")
    int odyssey$scroll();

    @Accessor("newMessageSinceScroll")
    boolean odyssey$unread();

    @Accessor("newMessageSinceScroll")
    void odyssey$unread(boolean unread);
}
