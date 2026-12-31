package odyssey.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import javax.imageio.ImageIO;
import odyssey.net.Wire;
import org.junit.jupiter.api.Test;

class ItemTest {
    @Test void labeledItemsAndBoundedPicture() throws Exception {
        var item = new Wire.Item("wynntils", "encoded", "Blade", 123);
        var chat = new Wire.Chat(1, "id", "guild", null, null, "g", "Pip", "buy encoded", "now", null, null, List.of(item), null, null, null);
        assertEquals("buy [Blade]", ItemCard.labels(chat));
        var png = ItemCard.png(java.util.Collections.nCopies(40, new ItemCard.Row("Blade", 123)));
        assertTrue(png.length < 65537);
        var decoded = ImageIO.read(new java.io.ByteArrayInputStream(png));
        assertTrue(decoded.getWidth() <= 512 && decoded.getHeight() <= 512);
    }
}
