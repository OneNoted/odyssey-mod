package odyssey.ui;

public enum Hue {
    MAIN(0), RED(0xFFF2202A), ORANGE(0xFFFF8911), GOLD(0xFFFFC322), LIME(0xFFA5E625), GREEN(0xFF2FDF6E), TEAL(0xFF1DD8BB),
    SKY(0xFF26B4FA), BLUE(0xFF3877FF), VIOLET(0xFF9E3FFF), PINK(0xFFFF34AC), BRONZE(0xFFC9803F);

    public final int color;

    Hue(int color) { this.color = color; }
}
