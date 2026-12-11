package com.codingame.game.view;

import java.util.Arrays;
import java.util.List;

/**
 * Position of the elements drawn on each background image. Coordinates are expressed in the
 * pixel space of the original artwork and converted to the 1920x1080 viewer space.
 */
public final class Layout {

    /** Axis aligned rectangle in viewer coordinates. */
    public static final class Rect {

        public final int x;
        public final int y;
        public final int width;
        public final int height;

        Rect(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        public int centerX() {
            return x + width / 2;
        }

        public int centerY() {
            return y + height / 2;
        }
    }

    /** Avatar frame and nickname area of one player. */
    public static final class PlayerSlot {

        public final Rect avatar;
        public final Rect name;

        PlayerSlot(Rect avatar, Rect name) {
            this.avatar = avatar;
            this.name = name;
        }
    }

    private static final int VIEWER_WIDTH = 1920;
    private static final int VIEWER_HEIGHT = 1080;

    public final String background;
    /** White area in the middle of the artwork where the board is drawn. */
    public final Rect frame;
    public final Rect team1Score;
    public final Rect team2Score;
    public final List<PlayerSlot> players;
    public final int scoreFontSize;

    private Layout(String background, Rect frame, Rect team1Score, Rect team2Score, int scoreFontSize,
            PlayerSlot... players) {
        this.background = background;
        this.frame = frame;
        this.team1Score = team1Score;
        this.team2Score = team2Score;
        this.scoreFontSize = scoreFontSize;
        this.players = Arrays.asList(players);
    }

    public static Layout forLeague(int level) {
        switch (level) {
            case 1:
                return league1();
            case 2:
            case 3:
                return league23();
            case 4:
                return league4();
            default:
                throw new IllegalArgumentException("No layout for league " + level);
        }
    }

    private static Layout league1() {
        Scaler s = new Scaler(5334, 3000);
        return new Layout("background1.png", new Rect(420, 0, 1082, 1080),
                s.rect(186, 1908, 916, 2416), s.rect(4420, 1908, 5153, 2416), 88,
                new PlayerSlot(s.rect(293, 1123, 800, 1631), s.rect(10, 736, 1100, 906)),
                new PlayerSlot(s.rect(4544, 1123, 5051, 1631), s.rect(4250, 736, 5334, 906)));
    }

    private static Layout league23() {
        Scaler s = new Scaler(4000, 2250);
        return new Layout("background2.png", new Rect(287, 9, 1342, 1066),
                s.rect(114, 1386, 565, 1633), s.rect(3537, 1386, 3888, 1633), 62,
                new PlayerSlot(s.rect(132, 898, 440, 1205), s.rect(10, 593, 564, 719)),
                new PlayerSlot(s.rect(3558, 898, 3866, 1205), s.rect(3440, 593, 4000, 719)));
    }

    private static Layout league4() {
        Scaler s = new Scaler(4000, 2250);
        return new Layout("background3.png", new Rect(287, 10, 1342, 1066),
                s.rect(113, 1056, 465, 1305), s.rect(3537, 1056, 3888, 1305), 62,
                new PlayerSlot(s.rect(166, 713, 403, 950), s.rect(10, 479, 564, 602)),
                new PlayerSlot(s.rect(166, 1407, 403, 1644), s.rect(10, 1816, 564, 1943)),
                new PlayerSlot(s.rect(3596, 713, 3833, 950), s.rect(3439, 479, 4000, 602)),
                new PlayerSlot(s.rect(3596, 1407, 3833, 1644), s.rect(3439, 1816, 4000, 1943)));
    }

    /** Converts artwork coordinates to viewer coordinates. */
    private static final class Scaler {

        private final int artWidth;
        private final int artHeight;

        Scaler(int artWidth, int artHeight) {
            this.artWidth = artWidth;
            this.artHeight = artHeight;
        }

        Rect rect(int x1, int y1, int x2, int y2) {
            int x = x1 * VIEWER_WIDTH / artWidth;
            int y = y1 * VIEWER_HEIGHT / artHeight;
            return new Rect(x, y, x2 * VIEWER_WIDTH / artWidth - x, y2 * VIEWER_HEIGHT / artHeight - y);
        }
    }
}
