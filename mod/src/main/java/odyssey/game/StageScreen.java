package odyssey.game;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import odyssey.platform.Client;
import odyssey.ui.Key;

public abstract class StageScreen extends Screen {
    protected final Stage stage;

    protected StageScreen(Stage stage) {
        super(Component.literal(stage.ui().title()));
        this.stage = stage;
    }

    @Override
    public void added() {
        super.added();
        stage.shown();
    }

    @Override
    public void removed() { stage.removed(this); }

    @Override
    public boolean isPauseScreen() { return false; }

    private static double pixels(double at) { return at * Minecraft.getInstance().getWindow().getGuiScale(); }

    @Override
    public void mouseMoved(double x, double y) {
        stage.safely(() -> {
            stage.ui().shift(Minecraft.getInstance().hasShiftDown());
            stage.ui().point(pixels(x), pixels(y));
            return true;
        });
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        stage.ui().shift(event.hasShiftDown());
        boolean second = event.button() == InputConstants.MOUSE_BUTTON_RIGHT;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT && !second) return false;
        mouseMoved(event.x(), event.y());
        return stage.safely(() -> stage.ui().press(second, twice));
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return (event.button() == InputConstants.MOUSE_BUTTON_LEFT || event.button() == InputConstants.MOUSE_BUTTON_RIGHT) && stage.safely(() -> {
            stage.ui().release();
            return true;
        });
    }

    @Override
    public boolean mouseScrolled(double x, double y, double across, double down) {
        stage.ui().wheel(down);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        stage.ui().shift(event.hasShiftDown() || shift(event));
        boolean undo = Client.shortcut(event, 'z'), redo = Client.shortcut(event, 'y');
        Key key = redo || undo && event.hasShiftDown() ? Key.REDO : undo ? Key.UNDO : Keys.of(event);
        return key != null && stage.safely(() -> stage.ui().key(key, event.hasShiftDown(), event.hasControlDownWithQuirk()));
    }

    private static boolean shift(KeyEvent event) { return event.key() == InputConstants.KEY_LSHIFT || event.key() == InputConstants.KEY_RSHIFT; }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (shift(event)) stage.ui().shift(false);
        return super.keyReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return stage.safely(() -> {
            stage.ui().type(event.codepointAsString());
            return true;
        });
    }

    @Override
    protected void updateNarrationState(NarrationElementOutput out) {
        String[] spoken = stage.ui().spoken();
        out.add(NarratedElementType.TITLE, spoken[0]);
        if (!spoken[1].isEmpty()) out.add(NarratedElementType.POSITION, spoken[1] + ", " + spoken[2]);
        if (!spoken[3].isEmpty()) out.add(NarratedElementType.HINT, spoken[3]);
    }
}
