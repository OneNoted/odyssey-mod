package odyssey.platform;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import odyssey.platform.mixin.ContainerScreenMixin;

public final class Client {
    public static final int MENU = 101, EDGE = 2;
    public static final Holder<SoundEvent> FANFARE = net.minecraft.sounds.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
    private static final Minecraft MC = Minecraft.getInstance();

    private Client() {}

    public static com.mojang.renderpearl.api.textures.GpuTextureView textureView(net.minecraft.resources.Identifier id) { return MC.getTextureManager().getTexture(id).textureView(); }
    public static ChatComponent chat() { return MC.gui.hud.getChat(); }
    public static Runnable texture(net.minecraft.resources.Identifier id, com.mojang.blaze3d.platform.NativeImage image) {
        var resource = net.minecraft.client.renderer.texture.TextureResources.from2dImage(id::toString, image);
        image.close();
        MC.getTextureManager().registerProvider(id, new net.minecraft.client.renderer.texture.ExternalTextureProvider(resource));
        return () -> { MC.getTextureManager().release(id); resource.close(); };
    }
    public static void browse(java.net.URI url) { com.mojang.blaze3d.Blaze3D.openUri(url); }
    public static ItemStack stack(net.minecraft.network.chat.HoverEvent.ShowItem hover) { return hover.item().create(); }
    public static List<net.minecraft.network.chat.Component> flat(net.minecraft.network.chat.Component line) {
        List<net.minecraft.network.chat.Component> out = new java.util.ArrayList<>();
        line.visitWithoutResult((style, text) -> {
            out.add(net.minecraft.network.chat.Component.literal(text).setStyle(style));
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return out;
    }
    public static void line(net.minecraft.network.chat.Component line) { MC.player.sendSystemMessage(line); }
    public static void firework(double x, double y, double z, List<net.minecraft.world.item.component.FireworkExplosion> stars) { MC.level.createFireworks(x, y, z, 0, 0, 0, stars, true); }
    public static void show(Screen screen) { MC.gui.setScreen(screen); }
    public static Screen shown() { return MC.gui.screen(); }
    public static java.util.Collection<?> bosses() { return (Object) MC.gui.hud.getBossOverlay() instanceof odyssey.platform.mixin.BossMixin bosses ? bosses.odyssey$bosses().values() : List.of(); }
    public static boolean loading() { return MC.gui.overlay() != null; }
    public static boolean reloaded() { return false; }
    public static ItemStack hovered(Screen screen) { return screen instanceof ContainerScreenMixin container && container.odyssey$hovered() != null ? container.odyssey$hovered().slot().getItem() : ItemStack.EMPTY; }
    public static boolean visible(AbstractWidget widget) { return widget.isVisible(); }
    public static List<AbstractWidget> widgets(Screen screen) { return Screens.getWidgets(screen); }
    public static boolean slots(GuiEventListener part) { return part instanceof SlotGroup || part instanceof SlotWidget; }
    public static void typing(GuiEventListener part, boolean on) { MC.onTextInputFocusChange(part, on); }

    public static void chars(Screen screen, Predicate<CharacterEvent> taken) { ScreenKeyboardEvents.allowCharType(screen).register((shown, event) -> !taken.test(event)); }

    public static void front(Screen screen, Consumer<Canvas> draw) {
        Canvas canvas = new Canvas();
        ScreenEvents.afterForeground(screen).register((shown, graphics) -> {
            graphics.nextStratum();
            draw.accept(canvas.on(graphics));
        });
    }

    public static void unfront() {}

    public static boolean frame(Screen screen, int[] out) {
        if (!(screen instanceof ContainerScreenMixin known)) return false;
        out[0] = known.odyssey$left();
        out[1] = known.odyssey$top();
        out[2] = known.odyssey$wide();
        out[3] = known.odyssey$tall();
        return true;
    }

    public static KeyMapping key(KeyMapping key) { return KeyMappingHelper.registerKeyMapping(key); }
    public static void sound(Holder<SoundEvent> sound, float pitch, float volume) { MC.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume)); }

    public static boolean shortcut(KeyEvent event, char letter) { return event.hasControlDownWithQuirk() && event.shortcutKey() == letter; }
    public static void resize() { MC.resizeGui(); }

    public static void prepare() { MC.getWindow().getPixelDensity(); }
    public static void writing(Screen screen, int x0, int y0, int x1, int y1) {
        if (screen != null) MC.textInputManager().setTextInputArea(x0, y0, x1, y1);
        else MC.textInputManager().stopTextInput();
    }
}
