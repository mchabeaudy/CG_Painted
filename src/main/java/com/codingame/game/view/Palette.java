package com.codingame.game.view;

/** Colours and fonts shared by the viewer classes. */
final class Palette {

    static final int BLUE = 0x2F8CFF;
    static final int ORANGE = 0xFF7A1A;
    /** By player index: team 0 (players 0 and 2) in blues, team 1 (players 1 and 3) in oranges. */
    static final int[] PLAYER = {BLUE, ORANGE, 0x3FC0E8, 0xFFA733};
    /** Lighter versions, for texts and glows. */
    static final int[] PLAYER_LIGHT = {0x8EC5FF, 0xFFB57A, 0x9BE2F5, 0xFFD08A};
    static final int[] PLAYER_DARK = {0x0B2E5C, 0x5C2605, 0x0B4458, 0x5C3A05};
    /** By team. */
    static final int[] TEAM = {BLUE, ORANGE};

    static final int BACKDROP = 0x0B0E14;
    static final int TRACK = 0x1A2030;
    static final int OUTLINE = 0x05070B;
    static final int STUN_TINT = 0x8A8FA8;
    static final int STAR_YELLOW = 0xFFE24A;
    /** Swirl tint of each portal pair. */
    static final int[] PORTAL_GLOW = {0xD9822B, 0x1D6FD6};

    /** Lato is the CodinGame font, the others are fallbacks. */
    static final String FONT = "Lato, Arial, Helvetica, sans-serif";

    private Palette() {
    }
}
