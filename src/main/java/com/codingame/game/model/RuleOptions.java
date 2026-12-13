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

    /**
     * Roles variant (exp4, lab only): players 0 and 1 are PAINTERS (paint their square automatically at the end of
     * every turn, cannot BOMB, PAINT = WAIT), players 2 and 3 are ATTACKERS (BOMB, and optionally the kit DASH /
     * BARRIER / SWAP; PAINT only when {@link #attackerPaints}).
     */
    public static final class Roles {

        public static final Roles OFF = new Roles(false, false, false, false, false, false, 5, 8, 10, 5, 3, 1, false);

        /**
         * Crates (exp5, lab only, needs roles): destructible, pushable blocks. A crate occupies a square like a wall
         * (robots and bombs are blocked), has {@link #hp} hit points; an attacker MOVE into it pushes it one square when
         * the square behind is free, HIT dir, a bomb exploding against it and a DASH into it each remove one hit point.
         */
        public static final class Crates {
            public static final Crates OFF = new Crates(false, 3, true);

            public final boolean enabled;
            public final int hp;
            /** Attackers may push (when false crates only block and break). */
            public final boolean push;

            public Crates(boolean enabled, int hp, boolean push) {
                this.enabled = enabled;
                this.hp = hp;
                this.push = push;
            }
        }

        public final boolean enabled;
        /** P-b: a stunned painter still paints its square (P-a: it does not). */
        public final boolean stunnedPaints;
        /** A1: attackers may PAINT (costs the turn). */
        public final boolean attackerPaints;
        public final boolean dash;
        public final boolean barrier;
        public final boolean swap;
        public final int dashCooldown;
        public final int barrierCooldown;
        public final int swapCooldown;
        public final int barrierTurns;
        public final int dashRange;
        /** Stun given by a DASH tackle (a bomb stuns for {@link Rules#STUN_DURATION}). */
        public final int dashStun;
        /** A tackled painter does not paint this turn either (the stun starts at once). */
        public final boolean tackleCancels;
        public final Crates crates;

        public Roles(boolean enabled, boolean stunnedPaints, boolean attackerPaints, boolean dash, boolean barrier,
                boolean swap, int dashCooldown, int barrierCooldown, int swapCooldown, int barrierTurns,
                int dashRange, int dashStun, boolean tackleCancels) {
            this(enabled, stunnedPaints, attackerPaints, dash, barrier, swap, dashCooldown, barrierCooldown,
                    swapCooldown, barrierTurns, dashRange, dashStun, tackleCancels, Crates.OFF);
        }

        public Roles(boolean enabled, boolean stunnedPaints, boolean attackerPaints, boolean dash, boolean barrier,
                boolean swap, int dashCooldown, int barrierCooldown, int swapCooldown, int barrierTurns,
                int dashRange, int dashStun, boolean tackleCancels, Crates crates) {
            this.crates = crates;
            this.tackleCancels = tackleCancels;
            this.dashStun = dashStun;
            this.enabled = enabled;
            this.stunnedPaints = stunnedPaints;
            this.attackerPaints = attackerPaints;
            this.dash = dash;
            this.barrier = barrier;
            this.swap = swap;
            this.dashCooldown = dashCooldown;
            this.barrierCooldown = barrierCooldown;
            this.swapCooldown = swapCooldown;
            this.barrierTurns = barrierTurns;
            this.dashRange = dashRange;
        }

        public boolean isPainter(int owner) {
            return enabled && owner < 2;
        }
    }

    public static final RuleOptions DEFAULT = new RuleOptions(false, true, ChargedShape.PLUS, false,
            Rules.BOMB_COOLDOWN);

    public final boolean amplifier;
    public final boolean manualRelay;
    public final ChargedShape shape;
    /** A second pass charges the bomb once more (bigger shape); otherwise the charge is capped at 1. */
    public final boolean stack;
    public final int bombCooldown;
    public final Roles roles;

    public RuleOptions(boolean amplifier, boolean manualRelay, ChargedShape shape, boolean stack, int bombCooldown) {
        this(amplifier, manualRelay, shape, stack, bombCooldown, Roles.OFF);
    }

    public RuleOptions(boolean amplifier, boolean manualRelay, ChargedShape shape, boolean stack, int bombCooldown,
            Roles roles) {
        this.roles = roles;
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
