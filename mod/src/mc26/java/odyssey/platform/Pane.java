package odyssey.platform;

import net.minecraft.client.input.PreeditEvent;
import odyssey.game.Stage;
import odyssey.game.Typing;

public final class Pane extends Typing {
    public Pane(Stage stage) { super(stage); }

    @Override
    public boolean preeditUpdated(PreeditEvent event) {
        stage.ui().draft(event == null ? "" : event.fullText(), event == null ? 0 : event.caretPosition());
        return true;
    }
}
