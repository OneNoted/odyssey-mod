package odyssey.hud;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Library;

final class Lands {
    record Land(String name, int x0, int z0, int x1, int z1, List<String> links) {
        boolean holds(double x, double z) { return x >= x0 && x < x1 && z >= z0 && z < z1; }
        long size() { return (long) (x1 - x0) * (z1 - z0); }
        double nearX(double x) { return Math.clamp(x, x0, x1); }
        double nearZ(double z) { return Math.clamp(z, z0, z1); }
    }

    private static Lands live = new Lands(null, -1);
    private final List<Land> all = new ArrayList<>();
    private final Map<String, Land> named = new HashMap<>();
    private final int version;

    Lands(Catalogue data, int version) {
        this.version = version;
        for (int id = 0; data != null && id < data.size(); id++) {
            if (data.kind(id) != Catalogue.Kind.TERRITORY) continue;
            Catalogue.Details d = data.details(id);
            if (d.sources().size() < 3) continue;
            Catalogue.Source low = d.sources().get(1), high = d.sources().get(2);
            Land land = new Land(data.name(id), low.x(), low.z(), high.x(), high.z(), d.notes().stream().sorted().toList());
            all.add(land);
            named.put(land.name, land);
        }
        all.sort(Comparator.comparingLong(Land::size));
    }

    static Lands now() {
        Library.Snapshot data = Library.snapshot();
        return live.version == data.version() ? live : (live = new Lands(data.catalogue(), data.version()));
    }

    Land at(double x, double z) {
        for (int i = 0; i < all.size(); i++) if (all.get(i).holds(x, z)) return all.get(i);
        return null;
    }

    Land named(String name) { return named.get(name); }
}
