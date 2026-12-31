package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.stream.Collectors;
import odyssey.preview.Invented;
import odyssey.preview.Letters;
import odyssey.preview.Preview;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

final class OwnedTest {
    private final World world = new World(Invented.catalogue());

    private Owners owned(int guilds, int by, long since) {
        List<Owners.Guild> all = new ArrayList<>();
        for (int i = 0; i < guilds; i++) all.add(new Owners.Guild("" + i, "Guild " + i, "G" + i, 0x445566 * (i + 1)));
        return new Owners(all, world.lands.stream().collect(Collectors.toMap(World.Land::name, land -> new Owners.Hold(by, since, false))));
    }

    private static void settle(WorldMap map, Preview.Stage stage) {
        for (int i = 0; i < 400 && (i < 3 || !map.drawn()); i++) {
            map.ahead(stage.ui);
            Worker.finish();
        }
        assertTrue(map.drawn());
    }

    @AfterEach
    void clear() { WorldMap.owned(Owners.NONE); }

    private static Preview.Stage stage() throws java.io.IOException {
        Preview.Stage stage = new Preview.Stage(Letters.own(), 2, 0xFF4F7DF3, 0xFFC4D7FF, true);
        stage.lookup("", 70, 105);
        return stage;
    }

    @Test
    void ownersThatArriveWhileTheMapIsBeingBuiltAreNotLost() throws Exception {
        List<String> problems = new ArrayList<>();
        var before = Worker.problems;
        Worker.problems = problems::add;
        try {
            Preview.Stage stage = stage();
            WorldMap map = WorldMap.get();
            settle(map, stage);
            WorldMap.owned(owned(9, 8, 0));
            CountDownLatch hold = new CountDownLatch(1);
            Worker.run(() -> {
                try {
                    hold.await();
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                }
            });
            for (int i = 0; i < 200 && map.drawn() || i < 5; i++) map.ahead(stage.ui);
            Owners later = owned(1, 0, 0);
            WorldMap.owned(later);
            map.ahead(stage.ui);
            hold.countDown();
            settle(map, stage);
            assertSame(later, map.areas().owners);
            assertTrue(map.areas().fills.stream().allMatch(box -> box.guild() == 0));
            assertEquals(List.of(), problems);
        } finally {
            Worker.problems = before;
        }
    }

    @Test
    void aNewTimeOrHeadquartersIsShownEvenWhenTheShapesStayTheSame() throws Exception {
        Preview.Stage stage = stage();
        WorldMap map = WorldMap.get();
        WorldMap.owned(owned(2, 1, 1000));
        settle(map, stage);
        for (int i = 0; i < 3; i++) map.tick(stage.ui);
        assertFalse(map.tick(stage.ui));
        WorldMap.owned(owned(2, 1, 5000));
        assertTrue(map.tick(stage.ui), "the page is drawn again");
        assertEquals(5000, map.owners().of(world.lands.getFirst().name()).since());
    }

    @Test
    void onlyAKnownGuildIsDrawnStronger() {
        Owners owners = owned(3, 1, 0);
        assertEquals(2, owners.index("2"));
        for (String unknown : new String[] {"", "7", null}) {
            int mine = owners.index(unknown);
            assertTrue(mine < -1, "neither a guild nor land without one");
        }
    }
}
