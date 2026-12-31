package odyssey.game;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;
import odyssey.Brand;
import odyssey.platform.Client;
import odyssey.ui.Key;

final class Keys {
    private static final KeyMapping.Category GROUP = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(Brand.ID, "main"));
    private static final List<String> HARMLESS = List.of("key.forward", "key.left", "key.back", "key.right", "key.jump", "key.sneak", "key.sprint", "key.repeatRecipeOrTrade");
    static final KeyMapping SETTINGS = unbound("settings"), FIND = unbound("find"), USES = unbound("uses"), PIN = unbound("pin"), MAP = unbound("map"), HIDE = unbound("hide"), HUD = unbound("hud"), LAYOUT = unbound("layout"), HOME = unbound("home");

    private Keys() {}

    static void start() {}

    private static KeyMapping unbound(String name) { return Client.key(new KeyMapping("key." + Brand.ID + "." + name, InputConstants.UNKNOWN.getValue(), GROUP)); }

    static boolean pressed(KeyMapping ours, int letter, KeyEvent event, boolean onOurs) {
        if (!ours.isUnbound()) return ours.matches(event);
        return event.key() == letter && !event.hasControlDown() && !event.hasAltDown() && (onOurs || free(event));
    }

    private static boolean free(KeyEvent event) {
        for (KeyMapping other : Minecraft.getInstance().options.keyMappings) if (other.matches(event) && !HARMLESS.contains(other.getName()) && !other.getName().startsWith("key.debug.")) return false;
        return true;
    }

    static Key of(KeyEvent event) {
        return event.isSelectAll() ? Key.ALL : event.isCopy() ? Key.COPY : event.isCut() ? Key.CUT : event.isPaste() ? Key.PASTE : switch (event.key()) {
            case InputConstants.KEY_TAB -> Key.TAB;
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> Key.ENTER;
            case InputConstants.KEY_ESCAPE -> Key.ESCAPE;
            case InputConstants.KEY_LEFT -> Key.LEFT;
            case InputConstants.KEY_RIGHT -> Key.RIGHT;
            case InputConstants.KEY_UP -> Key.UP;
            case InputConstants.KEY_DOWN -> Key.DOWN;
            case InputConstants.KEY_HOME -> Key.HOME;
            case InputConstants.KEY_END -> Key.END;
            case InputConstants.KEY_PAGEUP -> Key.PAGE_UP;
            case InputConstants.KEY_PAGEDOWN -> Key.PAGE_DOWN;
            case InputConstants.KEY_BACKSPACE -> Key.BACKSPACE;
            case InputConstants.KEY_DELETE -> Key.DELETE;
            case InputConstants.KEY_F10 -> event.hasShiftDown() ? Key.MENU : null;
            case Client.MENU -> Key.MENU;
            default -> null;
        };
    }
}
