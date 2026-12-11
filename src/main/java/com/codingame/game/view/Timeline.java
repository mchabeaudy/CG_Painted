package com.codingame.game.view;

/**
 * Moments of a turn animation, as fractions of the frame. See {@link Viewer} for the overview.
 */
final class Timeline {

    /** Delay between two commits that makes a change look instantaneous. */
    static final double INSTANT = 0.001;

    static final double MOVE_END = 0.4;
    /** A robot that paints its square without arriving on it this turn. */
    static final double PAINT_WITHOUT_MOVE = 0.05;

    static final double PORTAL_IN = 0.25;
    static final double PORTAL_OUT = 0.42;
    static final double PORTAL_END = 0.56;
    /** When a robot that used a portal paints its exit square. */
    static final double PORTAL_ARRIVAL = PORTAL_OUT + 0.04;

    static final double SHOT_START = 0.44;
    /** Flight time of a shot over one square. */
    static final double SHOT_STEP = 0.055;

    static final double BOMB_START = 0.42;
    /** Delay of the paint per square of distance to the bomb. */
    static final double BOMB_STEP = 0.07;
    static final double BOMB_END = 0.78;

    static final double CAPTURE_START = 0.62;
    /** Maximum duration between the first and the last wave of a capture. */
    static final double CAPTURE_SPAN = 0.22;
    /** Maximum delay between two waves of a capture. */
    static final double CAPTURE_MAX_STEP = 0.06;

    static final double SPAWN_START = 0.82;

    /** Duration of a square popping to its new colour. */
    static final double POP = 0.12;

    private Timeline() {
    }
}
