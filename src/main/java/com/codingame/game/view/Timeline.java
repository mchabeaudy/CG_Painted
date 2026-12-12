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

    /** PAINT commands: the square pops in the robot's colour. */
    static final double PAINT_TIME = 0.42;

    /** Bomb phase: launches, then {@code BOMB_SPEED} sub-steps of {@link #BOMB_STEP} each. */
    static final double BOMB_START = 0.45;
    static final double BOMB_STEP = 0.2;

    /** Duration of a square popping to its new colour. */
    static final double POP = 0.12;

    private Timeline() {
    }

    /** End of a sub-step of the bomb phase (sub-step 0 = start of the phase). */
    static double bombTime(int subStep) {
        return BOMB_START + BOMB_STEP * subStep;
    }
}
