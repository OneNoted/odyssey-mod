package odyssey.map;

public final class MapPlace {
    private MapPlace() {}

    public static int[] group(WorldMap map) {
        double scale = map.view.scale();
        for (Layout.Mark mark : map.marks(map.view.far())) {
            int x = (int) (map.wide / 2.0 + (mark.spot().x() - map.view.x()) * scale), y = (int) (map.tall / 2.0 + (mark.spot().z() - map.view.z()) * scale);
            if (mark.count() > 2 && mark.count() < 9 && x > 60 && x < map.wide - 200 && y > 40 && y < map.tall - 60) return new int[] {x, y};
        }
        throw new IllegalStateException("No group in view");
    }

    public static int places(Object under) { return under instanceof Layout.Mark mark ? mark.count() : under instanceof World.Spot ? 1 : 0; }

    public static boolean roomy(WorldMap map) {
        if (map.near == null) return false;
        double x = map.left + (map.near.x() - map.view.worldX(0)) * map.view.scale(), y = map.top + (map.near.z() - map.view.worldZ(0)) * map.view.scale();
        return map.aside ? map.free(x - 9 - map.nearWide, y, x - 9) : map.free(x + 9, y, x + 9 + map.nearWide);
    }
}
