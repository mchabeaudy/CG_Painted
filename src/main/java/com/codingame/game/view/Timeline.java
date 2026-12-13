package com.codingame.game.view;

/**
 * Moments of a turn animation, as fractions of the frame. See {@link Viewer} for the overview.
 */
final class Timeline {

    /** Delay between two commits that makes a change look instantaneous. */
    static final double INSTANT = 0.001;

    static final double MOVE_END = 0.4;

    static final double PORTAL_IN = 0.25;
    static final double PORTAL_OUT = 0.42;
    static final double PORTAL_END = 0.56;

    /** Dashes and swaps end (placeholder timing: after the moves, before the bombs). */
    static final double KIT_END = 0.44;

    /** Painters: the square pops in the robot's colour. */
    static final double PAINT_TIME = 0.42;

    /** Bomb phase: launches, then {@code BOMB_SPEED} sub-steps of {@link #BOMB_STEP} each. */
    static final double BOMB_START = 0.45;
    static final double BOMB_STEP = 0.2;

    /** End of the turn: stun stars of robots that are no longer stunned fade out. */
    static final double WAKE = 0.86;

    /** A crashed robot has glitched until then, then breaks into pixels. */
    static final double DISINTEGRATE_TIME = 0.15;

    /** Delay between two squares of the T cone, per square away from the impact. */
    static final double CONE_STAGGER = 0.035;

    /** Duration of a square popping to its new colour. */
    static final double POP = 0.12;

    private Timeline() {
    }

    /** End of a sub-step of the bomb phase (sub-step 0 = start of the phase). */
    static double bombTime(int subStep) {
        return BOMB_START + BOMB_STEP * subStep;
    }
}
