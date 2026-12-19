package com.codingame.game.view;

import com.codingame.game.model.Rules;
import com.codingame.game.model.TurnResult;
import com.codingame.gameengine.module.entities.Entity;
import com.codingame.gameengine.module.entities.GraphicEntityModule;

/**
 * Moments of a turn animation, as fractions of the frame, in the order of the rules: moves,
 * portals, dashes, swaps, bombs, painters. See {@link Viewer} for the overview.
 *
 * <p>A phase that has no event in the turn takes no time, and the others stretch to fill the frame
 * (at most {@link #MAX_STRETCH} times their nominal length), so a quiet turn is not slower than a
 * turn where everything happens. {@link #plan} sets the moments before the turn is animated; the
 * viewer is single threaded and animates one turn at a time.
 *
 * <p>Continuous motion does not follow the phases, otherwise robots and bombs would stop and start
 * again every turn. A robot that only walks (no portal, dash, swap, tackle or explosion on it) walks
 * until {@link #WALK_END}, the end of the frame, at constant speed when it keeps its direction
 * (see {@link RobotView#slideTo}). A bomb already rolling travels {@link Rules#BOMB_SPEED} squares
 * per frame at constant speed, without waiting for its sub-step ({@link #rollStart}, {@link #rollEnd}),
 * except that it has arrived when it explodes. The phases only date the events (paint, hits...).
 */
final class Timeline {

    /** Delay between two commits that makes a change look instantaneous. */
    static final double INSTANT = 0.01;

    /** Nominal lengths of the phases. */
    private static final double MOVE_LENGTH = 0.22;
    private static final double PORTAL_LENGTH = 0.14;
    private static final double DASH_LENGTH = 0.16;
    private static final double SWAP_LENGTH = 0.16;
    private static final double BOMB_ROLL_LENGTH = 0.34;
    private static final double BOMB_LAUNCH_LENGTH = 0.14;
    private static final double PAINT_LENGTH = 0.14;
    /** All the phases end before this moment, the rest of the frame lets the effects settle. */
    private static final double BUDGET = 0.9;
    private static final double MAX_STRETCH = 2.5;

    /** A walking robot with nothing else to do arrives at this moment: the end of the frame. */
    static final double WALK_END = 1.0;

    /** Rolling speed of a bomb that does not explode: one square every this fraction of the frame. */
    private static final double ROLL_PACE = 1.0 / Rules.BOMB_SPEED;

    // The moments below are rewritten by plan() for every turn; these values are only defaults.
    /** Walks of the robots that also do something else this turn end. */
    static double MOVE_END = 0.35;

    /** A portal jump: shrink into the entrance, appear at the exit, end of the pop. */
    static double PORTAL_IN = MOVE_END;
    static double PORTAL_OUT = 0.43;
    static double PORTAL_END = 0.5;

    /** Dashes: the dasher slides from {@code DASH_START} to {@code DASH_END}, a tackle hits at the end. */
    static double DASH_START = 0.35;
    static double DASH_END = 0.5;

    /** Swaps: the two robots vanish into the link at the start and reappear at the end. */
    static double SWAP_START = 0.5;
    static double SWAP_END = 0.64;
    /** The robots vanish into the link during this part of a swap, and reappear after it. */
    static final double SWAP_VANISH_SHARE = 0.45;

    /** Bomb phase: launches, then {@code BOMB_SPEED} sub-steps of {@link #BOMB_STEP} each. */
    static double BOMB_START = 0.64;
    static double BOMB_STEP = 0.17;

    /** Painters: the square pops in the robot's colour. */
    static double PAINT_TIME = 0.8;

    /** End of the turn: stun stars of robots that are no longer stunned fade out. */
    static final double STUN_END = 0.92;

    /** A crashed robot has glitched until then, then breaks into pixels. */
    static final double DISINTEGRATE_TIME = 0.15;

    /** Delay between two squares of the T cone, per square away from the impact. */
    static final double CONE_STAGGER = 0.035;

    /** Duration of a square popping to its new colour. */
    static final double POP = 0.12;

    private Timeline() {
    }

    /** Lays the phases of the turn out one after the other, skipping those without events. */
    static void plan(TurnResult result) {
        boolean rolls = false;
        for (int subStep = 1; subStep <= Rules.BOMB_SPEED; subStep++) {
            rolls |= !result.getBombMoves(subStep).isEmpty();
        }
        rolls |= !result.getExplosions().isEmpty();
        double move = result.getMoves().isEmpty() ? 0 : MOVE_LENGTH;
        double portal = result.getPortalJumps().isEmpty() ? 0 : PORTAL_LENGTH;
        double dash = result.getDashes().isEmpty() ? 0 : DASH_LENGTH;
        double swap = result.getSwaps().isEmpty() ? 0 : SWAP_LENGTH;
        double bomb = rolls ? BOMB_ROLL_LENGTH : result.getLaunches().isEmpty() ? 0 : BOMB_LAUNCH_LENGTH;
        double paint = PAINT_LENGTH;
        double stretch = Math.min(MAX_STRETCH, BUDGET / (move + portal + dash + swap + bomb + paint));
        double t = move * stretch;
        MOVE_END = t;
        PORTAL_IN = t;
        PORTAL_OUT = t + portal * stretch * 0.55;
        t += portal * stretch;
        PORTAL_END = t;
        DASH_START = t;
        t += dash * stretch;
        DASH_END = t;
        SWAP_START = t;
        t += swap * stretch;
        SWAP_END = t;
        BOMB_START = t;
        BOMB_STEP = (rolls ? BOMB_ROLL_LENGTH : BOMB_LAUNCH_LENGTH) * stretch / 2;
        t += bomb * stretch;
        PAINT_TIME = t;
    }

    /**
     * Shortens a scale or an opacity for the replay (the SDK writes up to 6 decimals): 3 decimals
     * below 0.2, 2 above, an error of at most half a pixel on the biggest sprite.
     */
    static double round3(double value) {
        return Math.abs(value) < 0.2 ? Math.round(value * 1000) / 1000.0 : Math.round(value * 100) / 100.0;
    }

    /** Commits the current state of the entities at {@code time} (fraction of the frame, rounded to 2 decimals: 8 ms, shorter replay). */
    static void commit(GraphicEntityModule graphics, double time, Entity<?>... entities) {
        graphics.commitEntityState(Math.round(time * 100) / 100.0, entities);
    }

    /** End of a sub-step of the bomb phase (sub-step 0 = start of the phase). */
    static double bombTime(int subStep) {
        return BOMB_START + BOMB_STEP * subStep;
    }

    /**
     * Start of a roll of a bomb already in flight.
     *
     * @param move 1 to n, the position of the roll among the {@code moves} rolls of the bomb this turn
     * @param explosionSubStep sub-step where it explodes, or -1 if it does not
     */
    static double rollStart(int move, int moves, int explosionSubStep) {
        return rollEnd(move - 1, moves, explosionSubStep);
    }

    /**
     * End of a roll of a bomb already in flight: constant speed across the frame, unless the bomb
     * explodes: the last roll then ends at the impact time (the rolls share the time before it).
     */
    static double rollEnd(int move, int moves, int explosionSubStep) {
        if (explosionSubStep < 0) {
            return move * ROLL_PACE;
        }
        return bombTime(explosionSubStep) * move / moves;
    }
}
