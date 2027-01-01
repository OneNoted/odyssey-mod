package odyssey.platform;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import odyssey.platform.mixin.LoadingOverlayMixin;

public final class Client {
    public static final int MENU = 348, EDGE = 4;
    public static final Holder<SoundEvent> FANFARE = Holder.direct(net.minecraft.sounds.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE);
    private static final Minecraft MC = Minecraft.getInstance();

    private Client() {}

    public static com.mojang.blaze3d.textures.GpuTextureView textureView(net.minecraft.resources.Identifier id) { return MC.getTextureManager().getTexture(id).getTextureView(); }
    public static ChatComponent chat() { return MC.gui.getChat(); }
    public static Runnable texture(net.minecraft.resources.Identifier id, com.mojang.blaze3d.platform.NativeImage image) {
        MC.getTextureManager().register(id, new net.minecraft.client.renderer.texture.DynamicTexture(id::toString, image));
        return () -> MC.getTextureManager().release(id);
    }
    public static void browse(java.net.URI url) { net.minecraft.util.Util.getPlatform().openUri(url); }
    public static ItemStack stack(net.minecraft.network.chat.HoverEvent.ShowItem hover) { return hover.item().copy(); }
    public static List<net.minecraft.network.chat.Component> flat(net.minecraft.network.chat.Component line) { return line.toFlatList(); }
    public static void line(net.minecraft.network.chat.Component line) { MC.player.displayClientMessage(line, false); }
    public static void firework(double x, double y, double z, List<net.minecraft.world.item.component.FireworkExplosion> stars) { MC.level.createFireworks(x, y, z, 0, 0, 0, stars); }
    public static void show(Screen screen) { MC.setScreen(screen); }
    public static Screen shown() { return MC.screen; }
    public static java.util.Collection<?> bosses() { return (Object) MC.gui.getBossOverlay() instanceof odyssey.platform.mixin.BossMixin bosses ? bosses.odyssey$bosses().values() : List.of(); }
    public static boolean loading() { return MC.getOverlay() != null; }
    public static boolean reloaded() { return MC.getOverlay() instanceof LoadingOverlayMixin overlay && overlay.odyssey$done() >= 0; }
    public static ItemStack hovered(Screen screen) { return (Object) screen instanceof Container container && container.odyssey$hovered() != null ? container.odyssey$hovered().getItem() : ItemStack.EMPTY; }
    public static boolean visible(AbstractWidget widget) { return widget.visible; }
    public static List<AbstractWidget> widgets(Screen screen) { return Screens.getButtons(screen); }
    public static boolean slots(GuiEventListener part) { return false; }
    public static void typing(GuiEventListener part, boolean on) {}
    public static void chars(Screen screen, Predicate<CharacterEvent> taken) {}
    public static void front(Screen screen, Consumer<Canvas> draw) { Container.Front.set(screen, draw); }
    public static void unfront() { Container.Front.set(null, null); }

    public static boolean frame(Screen screen, int[] out) {
        if (!((Object) screen instanceof Container known)) return false;
        out[0] = known.odyssey$left();
        out[1] = known.odyssey$top();
        out[2] = known.odyssey$wide();
        out[3] = known.odyssey$tall();
        return true;
    }

    public static KeyMapping key(KeyMapping key) { return KeyBindingHelper.registerKeyBinding(key); }
    public static void sound(Holder<SoundEvent> sound, float pitch, float volume) { MC.getSoundManager().play(SimpleSoundInstance.forUI(sound.value(), pitch, volume)); }

    public static boolean shortcut(KeyEvent event, char letter) { return event.hasControlDownWithQuirk() && event.key() == Character.toUpperCase(letter); }
    public static void resize() { MC.resizeDisplay(); }

    public static void prepare() {}
    public static void writing(Screen screen, int x0, int y0, int x1, int y1) {}
}
