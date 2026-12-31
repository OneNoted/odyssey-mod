package odyssey.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class EventsTest {
    @Test void templates() {
        for (String text : List.of("Jay has left the guild", "Pip has joined the guild, say hello!", "Jay has kicked Pip from the guild",
            "Jay has invited Pip to the guild", "Jay has uninvited Pip from the guild", "Jay has set Pip guild rank from Recruit to Chief",
            "Jay formed an alliance with Birds", "Jay revoked the alliance with Birds", "Jay rewarded 12 Apples to Pip",
            "Jay deposited 3x Stone to the Guild Bank (Everyone)", "Jay withdrew 1x Quartz from the Guild Bank (Everyone)",
            "Jay gifted Ⓚ 1 Fish to Birds", "Jay scheduled 17 Emeralds per hour to Birds", "Jay changed 2 upgrades on Harbor",
            "Jay changed 2 bonuses on Harbor", "Jay set Growth bonus to level 2 on Harbor", "Jay applied the loadout First on Harbor"))
            assertNotNull(Events.match(text), text);
        for (String text : List.of("Jay: Pip has left the guild", "You gifted Ⓚ 1 Fish to Birds", "Jay gifted 1 Fish to Birds",
            "Jay deposited 1x Stone to the Guild Bank (Chief)", "Jay changed 1 upgrades on Harbor", "Jay applied the loadout First on Deck on Harbor",
            "Jay has set Pip guild rank from Recruit to Recruit", "Jay rewarded x to y to z")) assertNull(Events.match(text), text);
    }

    @Test void localChangesPauseEvenWithEventsOff() {
        assertTrue(Events.parse(new Guild.Part("You have left Birds!", 0x00aaaa, null, null, List.of()), "Pip", n -> null).departure());
        String raw = Events.BADGE + " Jay has kicked Pip from\nenemy the guild";
        assertNull(Events.parse(new Guild.Part(raw, 5636095, null, null, List.of()), "Pip", n -> null));
        var parsed = Events.parse(new Guild.Part(raw.replace("enemy", Events.BAR), 5636095, null, null, List.of()), "Pip", n -> null);
        assertTrue(parsed.departure());
    }
}
