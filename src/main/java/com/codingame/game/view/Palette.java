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
    /** Tint of the robot sprites (white and grey art): the player colour, brightened so that robots stand out of their base. */
    static final int[] ROBOT = {0x5C8CFF, 0xFF8444, 0x6CC8FF, 0xFFC04A};
    /** Lighter versions, for texts and glows. */
    static final int[] PLAYER_LIGHT = {0x8FB3FF, 0xFFB085, 0xA6DEFF, 0xFFD58A};
    static final int[] PLAYER_DARK = {0x0B2556, 0x5C2305, 0x0B3A5C, 0x5C3A05};
    /** By team. */
    static final int[] TEAM = {BLUE, ORANGE};

    static final int BACKDROP = 0x0B0E14;
    static final int TRACK = 0x1A2030;
    static final int OUTLINE = 0x05070B;
    static final int STUN_TINT = 0x8A8FA8;
    static final int STAR_YELLOW = 0xFFE24A;
    /** Crash: the BUG text and the glitching robot. */
    static final int BUG_RED = 0xFF2D4A;
    /** "NO PAINT" of a knocked out painter. */
    static final int NO_PAINT = 0xFF8A8A;
    /** Rim of the attackers' badge. */
    static final int ATTACK_YELLOW = 0xFFD23F;
    /** Cooldown bars of the attackers when ready: dash, bomb, swap. */
    static final int[] COOLDOWN = {0xFFD23F, 0xFF5A3C, 0x5DE8FF};
    /** The same bars while the action recharges. */
    static final int[] COOLDOWN_DIM = {0x8F7A2E, 0x8F3A2C, 0x2F7F8F};
    /** Names of the three actions, in the order of the bars. */
    static final String[] COOLDOWN_NAMES = {"DASH", "BOMB", "SWAP"};

    /** Swirl tint of each portal pair. */
    static final int[] PORTAL_GLOW = {0xD9822B, 0x1D6FD6};

    /** Lato is the CodinGame font, the others are fallbacks. */
    static final String FONT = "Lato, Arial, Helvetica, sans-serif";

    private Palette() {
    }
}
