package com.codingame.game.view;

/** Colours and fonts shared by the viewer classes. */
final class Palette {

    static final int BLUE = 0x2C6BFF;
    static final int ORANGE = 0xFF6A1A;
    /**
     * By player index: team 0 (players 0 and 2) in blues, team 1 (players 1 and 3) in oranges.
     * Allies have close shades: a deep and a lighter one.
     */
    static final int[] PLAYER = {BLUE, ORANGE, 0x42B8FF, 0xFFAE24};
    /** Lighter versions, for texts and glows. */
    static final int[] PLAYER_LIGHT = {0x8FB3FF, 0xFFB085, 0xA6DEFF, 0xFFD58A};
    static final int[] PLAYER_DARK = {0x0B2556, 0x5C2305, 0x0B3A5C, 0x5C3A05};
    /** By team. */
    static final int[] TEAM = {BLUE, ORANGE};
    static final int[] TEAM_LIGHT = {0x8FB3FF, 0xFFB085};

    static final int BACKDROP = 0x0B0E14;
    static final int TRACK = 0x1A2030;
    static final int OUTLINE = 0x05070B;
    static final int STUN_TINT = 0x8A8FA8;
    static final int STAR_YELLOW = 0xFFE24A;
    /** Crash: the BUG text and the glitching robot. */
    static final int BUG_RED = 0xFF2D4A;
    /** Wake-up effect. */
    static final int HEAL_GREEN = 0x6BFFA8;
    /** Bomb cooldown bar: charging and ready. */
    static final int CHARGING = 0xFFB300;
    static final int READY = 0x5DFF7A;
    /** Swirl tint of each portal pair. */
    static final int[] PORTAL_GLOW = {0xD9822B, 0x1D6FD6};

    /** Lato is the CodinGame font, the others are fallbacks. */
    static final String FONT = "Lato, Arial, Helvetica, sans-serif";

    private Palette() {
    }
}
