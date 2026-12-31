package odyssey.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import odyssey.net.Model;
import org.junit.jupiter.api.Test;

class DirectoryTest {
    @Test void onlyExactRecentVerifiedAliasesInTheSameGrantResolve() {
        var grant = new Model.Relay(1, "g", List.of("Jay", "Pip"));
        var names = new Directory(grant);
        assertThrows(NullPointerException.class, () -> new Directory(null));
        names.learn(new Guild("Jay", "Little Bird", "hi"), 1);
        assertEquals("Jay", names.resolve("Little Bird", 1));
        assertNull(names.resolve("little bird", 1));
        names.learn(new Guild("Pip", "Little Bird", "hi"), 2);
        names.learn(new Guild("Jay", "Little Bird", "hi"), 3);
        assertNull(names.resolve("Little Bird", 4));
        names.learn(new Guild("Jay", "Little Bird", "hi"), 610000000000L);
        assertEquals("Jay", names.resolve("Little Bird", 610000000001L));
        assertNull(names.resolve("Little Bird", 1300000000000L));
        assertFalse(names.matches(new Model.Relay(2, "g", List.of("Jay"))));
    }
}
