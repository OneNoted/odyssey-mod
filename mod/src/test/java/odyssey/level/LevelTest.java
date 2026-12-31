package odyssey.level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import odyssey.preview.Letters;
import odyssey.preview.Preview.Stage;
import odyssey.ui.Paint;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class LevelTest {
    private static List<String> texts(Stage stage) {
        stage.ui.frame(1, 700, 430, 1, true, true);
        return stage.ui.labels().stream().map(Paint.Label::text).toList();
    }

    @ParameterizedTest
    @CsvSource({"1,Level 10,in 9 levels,9 levels to go", "9,Level 10,in 1 level,1 level to go", "34,Level 20,You,Reached", "54,Level 1,You,Reached"})
    void everyBodySaysHowFarItIsAndAClickShowsItLarge(int level, String body, String far, String large) throws Exception {
        Stage stage = new Stage(Letters.own(), 1, 0xFF4F7DF3, 0xFFC4D7FF, true, 700, 430).level(new Progress(level, 1350, 0, 5200, 540, 0, 0, null, Map.of()));
        assertTrue(texts(stage).containsAll(List.of("Level " + level, "3,850 XP to go", body, far, "You")), texts(stage).toString());
        assertTrue(texts(stage.press(body)).contains(large) && !texts(stage).contains("3,850 XP to go"), texts(stage).toString());
    }

    @ParameterizedTest
    @CsvSource({"427,240,3", "533,300,3", "640,360,2", "640,360,3", "480,270,4", "640,360,4", "512,288,5", "860,360,4", "573,240,6", "640,360,6", "480,270,8", "854,480,3"})
    void allBodiesFitTheirTextureInEveryWindow(int wide, int high, int dot) throws Exception {
        Stage stage = new Stage(Letters.own(), dot, 0xFF4F7DF3, 0xFFC4D7FF, true, wide, high).level(new Progress(34, 1350, 0, 5200, 540, 0, 0, null, Map.of()));
        stage.frame(1);
        assertEquals(7, stage.ui.bodies().size());
        for (Paint.Body one : stage.ui.bodies()) assertTrue(one.left() + one.side() <= Show.SHELF_WIDTH && one.side() <= Show.SHELF_HEIGHT, one.toString());
    }
}
