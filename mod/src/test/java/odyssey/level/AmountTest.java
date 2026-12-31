package odyssey.level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import odyssey.net.Model;
import odyssey.preview.Errands;
import odyssey.preview.Letters;
import odyssey.preview.Preview.Stage;
import org.junit.jupiter.api.Test;

final class AmountTest {
    @Test
    void largeNumbersAreShortAndNeverRoundedUp() {
        Map.of(0L, "0", 9_999L, "9,999", 10_000L, "10K", 180_000L, "180K", 999_999L, "999K", 1_250_000L, "1.2M", 2_000_000_000L, "2B", 4_199_999_999L, "4.1B", Long.MAX_VALUE, "9,223,372T")
            .forEach((amount, text) -> assertEquals(text, Amount.text(amount)));
    }

    @Test
    void aGuildGoalInBillionsIsDrawnWithItsWholeName() throws IOException {
        Errands all = new Errands().quests(new Model.Quest("g1", "guild", "guild", "Earn guild XP together", 4_199_999_999L, 5_000_000_000L, null, 12, null, "open", 40, null), Errands.raids(5_000_000_000L, "open"));
        Stage stage = new Stage(Letters.own(), 2, 0xFF4F7DF3, 0xFFC4D7FF, true);
        stage.ui.open(new QuestsView(all, all), 0);
        stage.ui.frame(1, 960, 540, 2, true, true);
        List<String> texts = stage.ui.labels().stream().map(odyssey.ui.Paint.Label::text).toList();
        assertTrue(texts.containsAll(List.of("4.1B / 5B", "Earn guild XP together", "2 / 2", "Complete 2 guild raids")), texts.toString());
    }
}
