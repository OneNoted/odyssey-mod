package odyssey.sidebar;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

final class ShelfTest {
    @Test
    void scrollingAndPagingPassEveryItemWhateverIsInTheWay() {
        Random random = new Random(176);
        int stood = 0;
        for (int round = 0; round < 3000; round++) {
            Box area = new Box(200, 0, 60 + random.nextInt(260), 80 + random.nextInt(200));
            List<Box> taken = new ArrayList<>();
            for (int i = random.nextInt(4); i > 0; i--) taken.add(new Box(area.x() + random.nextInt(area.w()), random.nextInt(area.h()), 10 + random.nextInt(220), 10 + random.nextInt(120)));
            Shelf shelf = Shelf.of(area, taken, 3 + random.nextInt(10), round % 3 == 0 ? 5 + random.nextInt(8) : 100, random.nextBoolean());
            if (shelf == null) continue;
            assertTrue(shelf.left() >= area.x() + Shelf.EDGE && shelf.right() <= area.right() - Shelf.EDGE && shelf.top() >= area.y() + Shelf.EDGE && shelf.top() + shelf.high() <= shelf.field().y(), shelf + " in " + area);
            stood++;
            int count = 1 + random.nextInt(300);
            for (int step : new int[] {1, shelf.page()}) {
                boolean[] seen = new boolean[count];
                for (int row = 0, end = shelf.last(count); row >= 0; row = row == end ? -1 : Math.min(end, row + step)) for (int cell = 0; cell < shelf.order().length; cell++) if (shelf.item(cell, row, count) >= 0) seen[shelf.item(cell, row, count)] = true;
                for (int item = 0; item < count; item++) assertTrue(seen[item], "item " + item + " of " + count + " by " + step + " rows in " + area + " with " + taken);
            }
        }
        assertTrue(stood > 1000, stood + " lists stood");
    }
}
