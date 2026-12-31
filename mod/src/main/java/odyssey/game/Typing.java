package odyssey.game;

import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import odyssey.platform.Client;

public class Typing implements GuiEventListener {
    protected final Stage stage;
    private boolean on;

    protected Typing(Stage stage) { this.stage = stage; }

    static void sync(Screen screen, Typing typing, boolean wanted) {
        if (wanted == typing.on) return;
        typing.on = wanted;
        if (wanted) screen.setFocused(typing);
        else if (screen.getFocused() == typing) screen.setFocused(null);
        Client.typing(typing, wanted);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return stage.safely(() -> {
            stage.ui().type(event.codepointAsString());
            return true;
        });
    }

    @Override
    public void setFocused(boolean focused) {
        if (!focused && on) stage.ui().blur();
    }

    @Override
    public boolean isFocused() { return on; }
}
