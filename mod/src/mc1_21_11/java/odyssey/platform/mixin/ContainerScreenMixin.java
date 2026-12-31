package odyssey.platform.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import odyssey.platform.Container;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
abstract class ContainerScreenMixin implements Container {
    @Shadow
    protected Slot hoveredSlot;
    @Shadow
    protected int leftPos, topPos, imageWidth, imageHeight;

    @Override
    public Slot odyssey$hovered() { return hoveredSlot; }

    @Override
    public int odyssey$left() { return leftPos; }

    @Override
    public int odyssey$top() { return topPos; }

    @Override
    public int odyssey$wide() { return imageWidth; }

    @Override
    public int odyssey$tall() { return imageHeight; }

    @Inject(method = "renderCarriedItem", at = @At("HEAD"), require = 0)
    private void odyssey$front(GuiGraphics graphics, int x, int y, CallbackInfo info) { Container.front(this, graphics); }
}
