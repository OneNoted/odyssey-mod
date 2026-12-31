package odyssey.platform;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.PreeditEvent;
import odyssey.game.Stage;
import odyssey.game.StageScreen;

public final class HostScreen extends StageScreen {
    private final Canvas canvas = new Canvas();

    public HostScreen(Stage stage) { super(stage); }

    @Override
    public void added() {
        super.added();
        minecraft.onTextInputFocusChange(this, true);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) { stage.draw(canvas.on(graphics)); }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {}

    @Override
    public boolean preeditUpdated(PreeditEvent event) {
        stage.ui().draft(event == null ? "" : event.fullText(), event == null ? 0 : event.caretPosition());
        return true;
    }
}
