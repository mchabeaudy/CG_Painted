package com.codingame.game.view;

/**
 * Position of the elements drawn on the background image (1920x1080 viewer space): the frame in
 * the middle where the board is drawn and one panel per team on each side.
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

    private static final int PANEL_WIDTH = 244;
    private static final int PANEL_MARGIN = 14;
    /** Hazard-striped band of the artwork that holds the team score. */
    private static final int BAND_Y = 262;
    private static final int BAND_HEIGHT = 84;
    private static final int PANEL_Y = 394;
    private static final int CARD_HEIGHT = 196;
    private static final int CARD_GAP = 14;
    private static final int PANEL_PADDING = 12;

    public final String background = "background.png";
    /** White area in the middle of the artwork where the board is drawn. */
    public final Rect frame = new Rect(287, 9, 1342, 1066);

    public static Layout standard() {
        return new Layout();
    }

    private Layout() {
    }

    /** Column of a team: team 0 on the left, team 1 on the right. */
    private static int panelX(int team) {
        return team == 0 ? PANEL_MARGIN : 1920 - PANEL_MARGIN - PANEL_WIDTH;
    }

    /** Background of the two player cards of a team. */
    public Rect panel(int team) {
        return new Rect(panelX(team), PANEL_Y, PANEL_WIDTH, 2 * CARD_HEIGHT + CARD_GAP + 2 * PANEL_PADDING);
    }

    /** Where the team score is displayed. */
    public Rect scoreBand(int team) {
        return new Rect(panelX(team), BAND_Y, PANEL_WIDTH, BAND_HEIGHT);
    }

    /** Card of the {@code slot}-th player (0 or 1) of the team. */
    public Rect card(int team, int slot) {
        return new Rect(panelX(team) + PANEL_PADDING, PANEL_Y + PANEL_PADDING + slot * (CARD_HEIGHT + CARD_GAP),
                PANEL_WIDTH - 2 * PANEL_PADDING, CARD_HEIGHT);
    }
}
