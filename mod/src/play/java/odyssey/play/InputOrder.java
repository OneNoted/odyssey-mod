package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import odyssey.platform.Client;

final class InputOrder extends Screen {
    private final StringBuilder trace = new StringBuilder();

    private InputOrder() { super(Component.empty()); }

    private boolean event(char key) {
        minecraft.execute(() -> trace.append(key));
        trace.append(Character.toUpperCase(key));
        return true;
    }

    @Override public boolean keyPressed(KeyEvent key) { return event('k'); }
    @Override public boolean charTyped(CharacterEvent text) { return event('t'); }
    @Override public boolean mouseClicked(MouseButtonEvent button, boolean twice) { return event('b'); }
    @Override public boolean mouseScrolled(double x, double y, double across, double down) { return event('s'); }

    static void check(Run run) {
        var screen = run.game.computeOnClient(mc -> new InputOrder());
        run.game.runOnClient(mc -> Client.show(screen));
        run.game.waitTicks(4);
        run.input.pressKey(InputConstants.KEY_A);
        run.input.typeChar('a');
        run.game.waitTick();
        run.input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        run.input.scroll(1);
        run.game.waitTick();
        Run.say(run.game.computeOnClient(mc -> "input order " + screen.trace));
        run.check("each handler finished before its nested task", () -> "KkTtBbSs".contentEquals(screen.trace));
        run.game.runOnClient(mc -> Client.show(null));
        run.game.waitTicks(5);
    }
}
