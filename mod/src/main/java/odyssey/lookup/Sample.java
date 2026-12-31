package odyssey.lookup;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import odyssey.lookup.Catalogue.Details;
import odyssey.lookup.Catalogue.Entry;
import odyssey.lookup.Catalogue.Feed;
import odyssey.lookup.Catalogue.Icon;
import odyssey.lookup.Catalogue.Kind;
import odyssey.lookup.Catalogue.Stat;
import odyssey.lookup.Catalogue.Tier;

final class Sample {
    private static final int SIZE = 120;

    private Sample() {}

    static Library.Snapshot snapshot() {
        Kind[] kinds = {Kind.WEAPON, Kind.ARMOUR, Kind.ACCESSORY, Kind.INGREDIENT};
        List<Entry> rows = new ArrayList<>();
        for (int i = 0; i < SIZE; i++) {
            List<Stat> base = List.of(new Stat("Fire damage", i, 2 * i, false, true), new Stat("Health", i, i, false, true)), more = List.of(new Stat("Walk speed", -i, i, true, true), new Stat("Mana regen", -9, -3, false, false));
            Details about = new Details(List.of("Strength " + i, "Agility 5"), base, more, List.of(), List.of("Slow"), List.of("One more thing"), i % 4 == 0 ? "Samples" : "", "A few words to read");
            rows.add(new Entry("Sample " + i, kinds[i % kinds.length], Tier.values()[1 + i % 7], "", i, new Icon("minecraft:stone", 0, "", ""), about));
        }
        Catalogue all = new Catalogue(Map.of(Feed.ITEMS, rows));
        return new Library.Snapshot(all, new Search(all), new Relations(all), new Names(all), 0);
    }
}
