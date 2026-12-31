package odyssey.platform.mixin;

import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenMixin {
    @Invoker("getHoveredSlot")
    SlotWidget odyssey$hovered();

    @Accessor("leftPos")
    int odyssey$left();

    @Accessor("topPos")
    int odyssey$top();

    @Accessor("imageWidth")
    int odyssey$wide();

    @Accessor("imageHeight")
    int odyssey$tall();
}
