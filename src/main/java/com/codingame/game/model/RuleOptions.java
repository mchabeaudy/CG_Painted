package com.codingame.game.model;

/**
 * Experimental rule variants, used only by the balance lab (src/test/.../lab). The default options
 * are the rules of docs/DESIGN.md; the referee never changes them.
 *
 * <p>Amplifier ("automatic relay"): a bomb entering the square of a robot of its owner's team never
 * explodes there and never stuns it; it keeps rolling in the same direction and becomes charged. A
 * charged explosion paints a bigger shape. With {@link #manualRelay} a teammate obeying
 * {@code BOMB dir} still redirects it (charging it as well), otherwise the BOMB command of such a
 * robot is a plain launch.
 */
public final class RuleOptions {

    /** Shape of a charged explosion. */
    public enum ChargedShape {
        /** The T plus the two squares beside the impact and the square two steps back (7). */
        PLUS,
        /** The 3x3 square centred on the impact (9). */
        SQUARE
    }

    public static final RuleOptions DEFAULT = new RuleOptions(false, true, ChargedShape.PLUS, false,
            Rules.BOMB_COOLDOWN);

    public final boolean amplifier;
    public final boolean manualRelay;
    public final ChargedShape shape;
    /** A second pass charges the bomb once more (bigger shape); otherwise the charge is capped at 1. */
    public final boolean stack;
    public final int bombCooldown;

    public RuleOptions(boolean amplifier, boolean manualRelay, ChargedShape shape, boolean stack, int bombCooldown) {
        this.amplifier = amplifier;
        this.manualRelay = manualRelay;
        this.shape = shape;
        this.stack = stack;
        this.bombCooldown = bombCooldown;
    }

    int maxCharge() {
        return stack ? 2 : 1;
    }
}
