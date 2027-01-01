package odyssey.ui;

public enum Thing {
    POTION("....##....|...#bb#...|..#ikkk#..|...#ik#...|..#ikkk#..|.#irrrrk#.|#irrrrrsk#|#irrrrrsk#|#irrrrssk#|.#krsssk#.|..#kkkk#..|...####...", Icon.STALL),
    CHAT("..########..|.#AAAAAAAA#.|#ABBBBBBBBC#|#ABiiBiiiBC#|#ABBBBBBBBC#|#ABiiiiBBBC#|#BBBBBBBBCC#|.#CBBCCCCC#.|..#BC#####..|..#C#.......|..##........", Icon.CHAT),
    BELL("....##....|...#mn#...|..#mnno#..|.#mnnnno#.|.#mnnnno#.|.#mnnnno#.|#mnnnnnno#|#nnnnnnoo#|.########.|...#no#...|....##....", Icon.BELL),
    WEAPONSMITHING("..#########.|.#eeeeeeeee#|#eefffffffg#|.##gfffffg#.|...##fgg##..|....#fgg#...|...#ffggg#..|..#eeffggg#.|...#######..", Icon.ANVIL),
    DUNGEON(".##..##..##.|#ee##ff##gg#|#eeffffffgg#|#eff####ffg#|#ef#k##k#fg#|#ef#k##k#fg#|#ekkkkkkkkg#|#ef#k##k#fg#|#efSkSSkSfg#|#efRkRRkRfg#|.##########.", Icon.GATE),
    RAID(".#........#.|#r#......#s#|#rr######ss#|#rMMMMMMNNs#|.#MMMMMMNN#.|.#M##MM##N#.|.#M##MM##N#.|.#MMM##MNN#.|..#MMMMNN#..|..#M#M#NN#..|...######...", Icon.SKULL),
    ALTAR(".....#......|....#F#.#...|...#FF##F#..|...#FEF#F#..|..#FEEFFG#..|..#FEEEFG#..|..#GFEFGG#..|.#eeeeeeef#.|..#ffffgg#..|..#ffffgg#..|.#ffffgggg#.|..########..", Icon.ALTAR),
    CAVE("....####....|..##eeff##..|.#eeffffgg#.|.#eff##ffg#.|#eef####fgg#|#eff####ffg#|#ef######fg#|#ef######gg#|#ff######gg#|.##########.", Icon.ARCH),
    CAMP(".....#......|....#R#.....|...#RR#.#...|...#RRS#R#..|..#RRRSRS#..|..#RQRRSS#..|.#SRQQRRS#..|.#SRQQRSS#..|.##SRRRS###.|#bbbccbbbcc#|.#ccddccdd#.|..########..", Icon.FLAME),
    CHEST("..########..|.#aaaaaaab#.|#abbbbbbbbc#|#abbbbbbbbc#|#ddddnndddd#|#abbbnobbbc#|#abbbbbbbbc#|#abbbbbbbbc#|#bccccccccd#|.##########.", Icon.GIFT),
    ORE("....####....|..##eeff##..|.#eeefffgg#.|#eBBffffffg#|#eBCffBBffg#|#effffBCffg#|#effBBfffgg#|#ffgBCffBgg#|.#fggffCBg#.|..#gggggg#..|...######...", Icon.PICK),
    QUEST("..########..|.#mmmmmmmm#.|#mnnn##nnno#|#mnnn##nnno#|#mnnn##nnno#|#mnnnnnnnno#|#mnnn##nnno#|.#nnnnnnoo#.|..#noo####..|..#oo#......|...##.......", Icon.CHAT),
    TRAVEL(".....##.....|.####bc#....|#AAAAAAA#...|#BBBBBBBB#..|#BBBBBBBBB#.|#BBBBBBBB#..|#CCCCCCC#...|.####bc#....|....#bc#....|....#bc#....|...#bbcc#...|....####....", Icon.SIGN),
    HOUSING("...######...|..#iFFiiG#..|.#FiiFFiiG#.|#FFiiFFiiGG#|#FFiiFFiiGG#|#FFiiFFiiGG#|.#FiiFFiiG#.|..#FiFFiG#..|...#b##c#...|...#bbcc#...|...#bccc#...|....####....", Icon.BALLOON),
    EVENT(".......##.#.|.....##QR#S#|...##QRR#RS#|..#QQRRRRS#.|.#QQQRRRSS#.|.#eeffRRS#..|#eeffgRRS#..|#effffgSS#..|#effggg##...|.#ffgg#.....|..####......", Icon.CLOCK),
    GUILD(".....##.....|.#..#mn#..#.|#m#.#nn#.#o#|#mn#mnno#no#|#mnnmnnonno#|#mnnnnnnnno#|#mnnrrssnno#|#nnnrrssnoo#|.#oooooooo#.|..########..", Icon.CROWN),
    ARROW(".....#.....|....#i#....|...#iik#...|...#iik#...|..#iiikk#..|..#iiikk#..|.#iiiikkk#.|.#iii#kkk#.|#iii#.#kkk#|#ii#...#kk#|.##.....##.", Icon.TO_NORTH),
    ARROW_NORTHEAST("........##.|.....###ii#|...##iiiik#|.##iiiikk#.|#iiiiiikk#.|#iiiiikkk#.|.####ikk#..|....#ikk#..|....#kk#...|....#kk#...|.....##....", Icon.TO_NORTH_EAST),
    PIN("...####...|..#rrrr#..|.#rrrrrs#.|#rrriirss#|#rrriirss#|#rrrrrsss#|.#rrrrss#.|..#rrss#..|...#rs#...|...#rs#...|....##...."),
    WEAPON("........###.|.......#iie#|......#iiek#|.....#iiek#.|..#.#iiek#..|.#n#iiek#...|.#nniek#....|..#nnk#.....|..#cnnn#....|.#bc##o#....|#bc#..#.....|.##.........", Icon.SWORD),
    ARMOUR("..##....##..|.#AA#..#BB#.|#AABB##BBCC#|#ABBBBBBBBC#|#BBABBBBBCC#|#BC#ABBBC#C#|.##ABBBBC##.|..#ABBBBC#..|..#ABBBCC#..|..#BBBCCC#..|...######...", Icon.SHIRT),
    RING("...####...|..#irrs#..|..#rrrs#..|..#rrss#..|..#mnno#..|.#mn##no#.|#mn#..#no#|#mn#..#no#|#mn#..#no#|.#mn##no#.|..#nnoo#..|...####...", Icon.RING),
    SCROLL(".##########.|#MMMMMMMMNO#|#NNNNNNNNOO#|.#MMMMMMNO#.|.#MccccMNO#.|.#MMMMMMNO#.|.#McccMMNO#.|.#MMMMMMNO#.|#MMMMMMMMNO#|#NNNNNNNNOO#|.##########.", Icon.PAGE),
    EMERALD("...####...|..#tttu#..|.#ttuuuv#.|#ttuuuuvv#|#tuttuuvv#|#tutuuuvv#|#tutuuuvv#|#tuuuuuvv#|#uuuuuvvv#|.#uuuvvv#.|..#vvvv#..|...####...", Icon.EMERALD),
    TOOL("..#####.....|.#eeeee##...|..#ffffff#..|...###bffe#.|....#bc#ffe#|...#bc#.#fe#|..#bc#..#fg#|.#bc#...#fg#|#bc#....#fg#|#c#.....#g#.|.#.......#..", Icon.PICK),
    MARKET("......#####.|.....#iiiik#|....#iii##k#|...#iiii##k#|..#iittiiik#|.#iituuviik#|#iiiuuvvkk#.|.#iiiuvkk#..|..#iiikk#...|...#ikk#....|....###.....", Icon.TAG),
    STALL(".##########.|#rriirriirr#|#rriirriirr#|#rriirriiss#|#sskksskkss#|#b########c#|#b########c#|#aaaaaaaaab#|#bbbbbbbbbc#|#bccccccccd#|.##########.", Icon.STALL),
    IDENTIFIER("...####.....|..#eeef#....|.#eAAABg#...|#eAiABBBg#..|#eAABBBBg#..|#eABBBBBg#..|.#fBBBCg#...|..#fgggbb##.|...####bbbc#|.......#bcc#|........#c#.|.........#..", Icon.SEARCH),
    SMITH("..########..|.#eeeeeeef#.|#eeffffffgg#|#eeffffffgg#|.#fffffggg#.|..###bc###..|....#bc#....|....#bc#....|....#bc#....|....#cd#....|.....##.....", Icon.HAMMER),
    MOUNT("....#.#.....|...#b#b#....|..#abbbb#...|.#abbbbbd#..|.#a#bbbbcd#.|#abbbbbbcdd#|#abbbbbbbcd#|.#cc#abbbcd#|..###abbbcd#|...#abbbbcc#|...#abbbbbc#|....#######.", Icon.HORSESHOE),
    ALCHEMISM("..##..#.....|.#tt##t###..|.#tuutuuuv#.|#etuuuuuuvg#|#eguuuuuvgg#|.#eggggggg#.|#eeffffffgg#|#eefffffggg#|.#ffffffgg#.|.#gg####gg#.|..##....##..", Icon.ANVIL),
    ARMOURING("...######...|..#eeefff#..|.#eeffffgg#.|.#effffffg#.|.#e######g#.|.#eff##ffg#.|.#eff##fgg#.|.#fff##ggg#.|..###bc###..|..#bbbccc#..|...######...", Icon.ANVIL),
    COOKING(".....##.....|..###ff###..|.#eeeffffg#.|#eefffffggg#|.#irrrrrrs#.|#rirrrrrrss#|.#irrrrrrs#.|.#rrrrrrss#.|.#rrrrrsss#.|..#rsssss#..|...######...", Icon.ANVIL),
    JEWELING("...######...|..#pppqqq#..|.#ppipqqqw#.|#ppppqqqqww#|.#pqqqqqww#.|..#pqqqww#..|..##qqww##..|.#bb#qw#cc#.|.#bbbbcccc#.|.#bccccccd#.|..########..", Icon.ANVIL),
    SCRIBING("........###.|......##iii#|.....#iiiik#|....#iiikik#|...#iiikik#.|...#iikiik#.|...#ikikk#..|..##kk###...|.#eekgg#....|.#BCCCC#....|.#BBCCC#....|..#####.....", Icon.ANVIL),
    TAILORING(".########.|#abbbbbbc#|#bccccccd#|.#rrrrrs#.|.#ssssss#.|.#rrrrrs#.|.#ssssss#.|.#rrrrrs#.|#abbbbbbc#|#bccccccd#|.########.", Icon.ANVIL),
    WOODWORKING(".##.........|#ee#........|#fee#.......|#ffee#......|#gffee#.....|.##ffee#....|.#gfffee##..|..##ffeeaa#.|..#gfffa##b#|...###ab##b#|......#bbc#.|.......###..", Icon.ANVIL),
    WOOD("..########..|.#NNNbbbbb#.|#NMMMNbbbbb#|#NMOMNbbbcc#|#NMOMNccbbb#|#NMOMNbbbcc#|#NMMMNcccbc#|.#NNNcccdd#.|..########..", Icon.LEAF),
    CROP("..#..#..#..|.#m##n##o#.|#mn#mno#no#|#mn#mno#no#|#mn#mno#no#|.#n##n##o#.|.#u##u##v#.|.#tu#u#uv#.|..#tuuuv#..|...#tuv#...|...#tuv#...|....###....", Icon.LEAF),
    FISH(".....##.....|...##RR#..#.|..#QRRRR##S#|.#QRRiRRRSS#|#QR#RiRRRS#.|#RRRRiRRSS#.|.#RRRkSS#SS#|..#SSSS#.#S#|...####...#.", Icon.FISH),
    MINIQUEST("..######..|.#tttttt#.|#tuu##uuv#|#tuu##uuv#|#uuuuuuuv#|#uuu##uuv#|.#uuuuvv#.|..#uv###..|..#v#.....|...#......", Icon.CHAT),
    CORRUPTED(".##..##..##.|#FF##GG##HH#|#FFGGGGGGHH#|#FGG####GGH#|#FG#G##G#GH#|#FG#G##G#GH#|#FGGGGGGGGH#|#FG#G##G#GH#|#FGEGEEGEGH#|#FGFGFFGFGH#|.##########.", Icon.GATE),
    DISCOVERY("...######...|..#mnnnno#..|.#mnnnnnno#.|#mniiiirrno#|#mniiirrkno#|#mniir#kkno#|#mniB#kkkno#|#mnBBkkkkno#|.#nBkkkkoo#.|..#noooo##..|...#####....", Icon.COMPASS),
    SHIP(".....#......|....#c#.....|...#ici##...|..#iiciik#..|.#iiiciikk#.|.#iiiciiik#.|#iiiiciiikk#|.####c#####.|#abbbbbbbbc#|.#bbbbbbcc#.|..#cccccd#..|...######...", Icon.SHIP),
    SHRINE("....##....|...#ef#...|..#eefg#..|.#eeffgg#.|.#efttfg#.|.#etfftg#.|.#etfftg#.|.#efttfg#.|.#efffgg#.|#eefffggg#|#ffgggggg#|.########.", Icon.ALTAR),
    PORTAL("....####....|..##AAAA##..|.#AAAAABBB#.|.#AA####BB#.|#AA##AB##BB#|#AA#AiiB#BC#|#AB#Bi#B#BC#|#ABB###B#BC#|.#BBBBB##C#.|.#BBB###CC#.|..##CCCC##..|....####....", Icon.PORTAL),
    FIGHT(".##......##.|#ii#....#ek#|#iei#..#iek#|.#iei##iek#.|..#ieiiek#..|...#ieek#...|.#.#iekk#.#.|#n#iekiek#o#|.#nek##eno#.|.#bnn##noc#.|#bb#n##o#cc#|.##.#..#.##.", Icon.SWORDS),
    UPGRADER(".....##.....|....#tu#....|...#ttuu#...|..#ttuuuu#..|.#ttuuuuvv#.|#ttuuuuuuvv#|.###tuuv###.|...#tuuv#...|...#tuuv#...|...#uvvv#...|....####....", Icon.TO_NORTH),
    KEY("..####..|.#mnno#.|#mn##no#|#mn##no#|.#nnoo#.|..#no#..|..#no#..|..#nnn#.|..#no#..|..#nnn#.|..#oo#..|...##...", Icon.KEY),
    EVERYTHING(".####..####.|#rrrs##mnno#|#rrrs##nnno#|#rrrs##nnno#|#ssss##oooo#|.####..####.|.####..####.|#tuuv##ABBC#|#uuuv##BBBC#|#uuuv##BBBC#|#vvvv##CCCC#|.####..####.", Icon.GRID),
    HERB("........##..|......##tt#.|....##ttuuu#|...#ttuuuuv#|..#tuuuutuv#|.#tuuuutuuv#|.#tuuutuuv#.|.#uuutuuvv#.|.#uutuuvv#..|.#vtuvv##...|#vv####.....|.##.........", Icon.LEAF),
    BOOK(".#########.|#GEFFFFFFG#|#GFFFFFFFG#|#GFFFmnFFG#|#GFFFnoFFG#|#GFFFFFFFG#|#GFFFFFFFG#|#GGGGGGGGG#|#GiiiiiikG#|#GGGGGGGGG#|.#########.", Icon.BOOK),
    BUG("..##....##..|.#g#....#g#.|..#g####g#..|...#ffgg#...|.##rrrsss##.|#g#rr##ss#g#|.##r#rs#s##.|#g#rr##ss#g#|.##r#rs#s##.|#g#rrrsss#g#|.#.#rrss#.#.|....####....", Icon.FLAME),
    ARROW_EAST(ARROW, 1, Icon.TO_EAST),
    ARROW_SOUTHEAST(ARROW_NORTHEAST, 1, Icon.TO_SOUTH_EAST),
    ARROW_SOUTH(ARROW, 2, Icon.TO_SOUTH),
    ARROW_SOUTHWEST(ARROW_NORTHEAST, 2, Icon.TO_SOUTH_WEST),
    ARROW_WEST(ARROW, 3, Icon.BACK),
    ARROW_NORTHWEST(ARROW_NORTHEAST, 3, Icon.TO_NORTH_WEST);

    public static final int WIDE = 128, TOP = 128, MOST = 16;
    private static final int CELL = MOST + 2, ACROSS = WIDE / CELL, LINE = 0xFFF6F6F7, CALM = 0xFF6F6A8C, DARK = 0xFF1B1830;
    static final int PLAIN = 0, LINED = 1, BARE = 2;
    private static final Thing[] ARROWS = {ARROW, ARROW_NORTHEAST, ARROW_EAST, ARROW_SOUTHEAST, ARROW_SOUTH, ARROW_SOUTHWEST, ARROW_WEST, ARROW_NORTHWEST};
    public static final int TALL = TOP + Math.ceilDiv(3 * values().length, ACROSS) * CELL;

    public final int wide, tall, glow;
    public final Icon mark;
    private final String[] rows;

    Thing(String dots) { this(dots, Icon.PIN); }

    Thing(String dots, Icon mark) { this(dots.split("\\|"), mark); }

    Thing(Thing drawn, int quarters, Icon mark) { this(turn(drawn.rows, quarters), mark); }

    Thing(String[] rows, Icon mark) {
        this.rows = rows;
        wide = rows[0].length();
        tall = rows.length;
        this.mark = mark;
        glow = glow();
    }

    private static String[] turn(String[] rows, int quarters) {
        if (quarters == 0) return rows;
        String[] out = new String[rows[0].length()];
        for (int y = 0; y < out.length; y++) {
            StringBuilder row = new StringBuilder();
            for (int x = rows.length - 1; x >= 0; x--) row.append(rows[x].charAt(y));
            out[y] = row.toString();
        }
        return turn(out, quarters - 1);
    }

    private int glow() {
        double[] sum = new double[4];
        for (int y = 0; y < tall; y++) for (int x = 0; x < wide; x++) {
            int color = color(x, y), r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
            double much = color == 0 ? 0 : Math.pow((Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b))) / 255.0, 2);
            sum[0] += r * much;
            sum[1] += g * much;
            sum[2] += b * much;
            sum[3] += much;
        }
        return sum[3] < 2 ? 0 : 0xFF000000 | (int) (sum[0] / sum[3]) << 16 | (int) (sum[1] / sum[3]) << 8 | (int) (sum[2] / sum[3]);
    }

    public static Thing named(String name, Thing otherwise) {
        for (Thing thing : values()) if (thing.name().equalsIgnoreCase(name)) return thing;
        return otherwise;
    }

    public static Thing arrow(int eighths) { return ARROWS[eighths & 7]; }

    int left(int edge) { return (3 * ordinal() + edge) % ACROSS * CELL; }
    int top(int edge) { return TOP + (3 * ordinal() + edge) / ACROSS * CELL; }

    public int color(int x, int y) {
        if (x < 0 || y < 0 || x >= wide || y >= tall) return 0;
        return switch (rows[y].charAt(x)) {
            case '#' -> DARK;
            case 'a' -> 0xFFC6893D;
            case 'b' -> 0xFF965D27;
            case 'c' -> 0xFF693D19;
            case 'd' -> 0xFF3E2410;
            case 'e' -> 0xFFC0C1C7;
            case 'f' -> 0xFF8C8C94;
            case 'g' -> 0xFF5B5B63;
            case 'i' -> 0xFFF6F6F7;
            case 'k' -> 0xFFA5A5B0;
            case 'm' -> 0xFFF5E948;
            case 'n' -> 0xFFF3BE10;
            case 'o' -> 0xFFC6740D;
            case 'r' -> 0xFFD91C16;
            case 's' -> 0xFF96121A;
            case 'A' -> 0xFF72D8F4;
            case 'B' -> 0xFF1997F1;
            case 'C' -> 0xFF1351C4;
            case 'E' -> 0xFFE5ADF4;
            case 'F' -> 0xFFA941F0;
            case 'G' -> 0xFF6818C4;
            case 'M' -> 0xFFF5E9C0;
            case 'N' -> 0xFFDDC181;
            case 'O' -> 0xFFA37B3D;
            case 'Q' -> 0xFFF5EA72;
            case 'R' -> 0xFFF2980F;
            case 'S' -> 0xFFDC430C;
            case 't' -> 0xFF9BF49E;
            case 'u' -> 0xFF1DCA59;
            case 'v' -> 0xFF0F773A;
            case 'p' -> 0xFFF3A4DC;
            case 'q' -> 0xFFF036A3;
            case 'w' -> 0xFF981669;
            case 'H' -> 0xFF3C1174;
            default -> 0;
        };
    }

    public int calm(int x, int y) {
        int color = color(x, y);
        return color == 0 || color == DARK ? color : Color.mix(color, CALM, .13);
    }

    int color(int x, int y, int edge) {
        int color = calm(x, y), west = color(x - 1, y), east = color(x + 1, y), north = color(x, y - 1), south = color(x, y + 1);
        if (edge == LINED && color == 0 && (west | east | north | south) != 0) return LINE;
        return edge == BARE && color == DARK && (west == 0 || east == 0 || north == 0 || south == 0) ? 0 : color;
    }

    public static void draw(int[] sheet) {
        for (Thing thing : values()) for (int y = 0; y < thing.tall + 2; y++) for (int x = 0; x < thing.wide + 2; x++) {
            for (int edge : new int[] {PLAIN, BARE}) if (x < thing.wide && y < thing.tall) sheet[(thing.top(edge) + y) * WIDE + thing.left(edge) + x] = thing.color(x, y, edge);
            sheet[(thing.top(LINED) + y) * WIDE + thing.left(LINED) + x] = thing.color(x - 1, y - 1, LINED);
        }
    }
}
