package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import odyssey.home.PictureView;
import odyssey.home.PictureView.Place;
import odyssey.preview.HomeScenes;
import odyssey.preview.Letters;
import odyssey.preview.Preview.Stage;
import odyssey.preview.Wider;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class PictureTest {
    private static final int WIDE = 480, TALL = 270, MARGIN = 16;

    private static Node find(Node node, String key) {
        if (key.equals(node.key)) return node;
        for (Node kid : node.kids) {
            Node found = find(kid, key);
            if (found != null) return found;
        }
        return null;
    }

    @ParameterizedTest
    @CsvSource({"9,7", "1,1", "16,900", "40,400", "60,60", "192,120", "333,217", "640,400", "640,60", "1000,3", "1920,1080", "2500,900", "3000,2600", "4096,4096", "4096,2"})
    void theRowBelowEndsWithThePictureOrSitsInItsMiddle(int w, int h) throws Exception {
        for (int scale = 1; scale <= 4; scale++) for (boolean broad : new boolean[] {false, true}) {
            Letters letters = Letters.own();
            Stage stage = new Stage(broad ? new Wider(letters) : letters, scale, 0xFF4F7DF3, 0xFFC4D7FF, true);
            HomeScenes.picture(stage, PictureView.State.READY, w, h);
            Node root = stage.ui.window(), picture = find(root, "picture"), sender = find(root, "sender"), keys = find(root, "keys");
            int left = picture.at[0] - 1, right = picture.at[0] + picture.size[0] + 1, end = keys.at[0] + keys.size[0];
            String what = w + "x" + h + " at " + scale;
            assertTrue(sender.at[0] + sender.size[0] < keys.at[0], what + ": the sender touches the buttons");
            if (sender.at[0] == left) assertEquals(right, end, what);
            else {
                assertTrue(right - left < 160, what + " has room for both ends");
                assertTrue(Math.abs(sender.at[0] - (WIDE - end)) <= 1, what + ": the group is not in the middle");
            }
            assertEquals(8, sender.at[1] - picture.at[1] - picture.size[1] - 1, what);
        }
    }

    @ParameterizedTest
    @CsvSource({"9,7", "1,1", "40,400", "192,120", "640,400", "640,60", "1920,1080", "3000,2600", "2500,900", "16,4000"})
    void picturesGrowInWholeStepsAndFillTheRoomWithEqualMargins(int w, int h) {
        for (int dot = 1; dot <= 4; dot++) {
            Place place = Place.of(w, h, WIDE, TALL, dot);
            int roomX = (WIDE - 2 * MARGIN - 2) * dot, roomY = (TALL - 2 * MARGIN - 2 - PictureView.FOOT) * dot;
            assertTrue(place.wide() <= roomX && place.tall() <= roomY);
            if (w <= roomX && h <= roomY) {
                assertEquals(0, place.wide() % w);
                assertEquals(place.wide() / w, place.tall() / h, "Both ways by the same step");
                assertTrue(place.wide() + w > roomX || place.tall() + h > roomY, "One more step would not fit");
            } else assertTrue(place.wide() == roomX || place.tall() == roomY, "A large one reaches the margin");
            assertTrue(Math.abs(place.left() - (WIDE * dot - place.left() - place.wide())) <= 1);
            assertTrue(Math.abs(place.top() - (TALL * dot - place.top() - place.tall() - PictureView.FOOT * dot)) <= 1);
        }
    }
}
