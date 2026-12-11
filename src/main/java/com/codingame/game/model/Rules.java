package com.codingame.game.model;

/** Constants of the game rules shared by every league (docs/DESIGN.md section 3). */
public final class Rules {

    public static final int PLAYER_COUNT = 2;
    public static final int MAX_TURNS = 100;
    public static final int SHOOT_RANGE = 4;
    /** Cooldown given to a robot that just shot. */
    public static final int SHOOT_COOLDOWN = 5;
    /** Stun given to a robot hit by an enemy shot. */
    public static final int STUN_DURATION = 2;
    /** Manhattan radius of a paint bomb explosion. */
    public static final int BOMB_RADIUS = 2;
    /** A pair of bombs appears every BOMB_INTERVAL turns. */
    public static final int BOMB_INTERVAL = 8;
    public static final int MAX_BOMBS = 4;
    /**
     * Biggest area that can be captured at once. Without a limit, a single wall of paint across the
     * map decided the game (measured with BalanceLab: one capture took up to 60% of the board).
     */
    public static final int MAX_CAPTURE_SIZE = 25;

    private Rules() {
    }

    /** Index of the other player. */
    public static int opponent(int player) {
        return 1 - player;
    }
}
