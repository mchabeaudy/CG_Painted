package com.codingame.game.model;

/** Constants of the game rules shared by every league (docs/DESIGN.md section 3). */
public final class Rules {

    /**
     * Always 4 players: team 0 = players 0 and 2, team 1 = players 1 and 3. Players 0 and 1 are
     * painters, 2 and 3 attackers ({@link Role}).
     */
    public static final int PLAYER_COUNT = 4;
    public static final int TEAM_COUNT = 2;
    public static final int MAX_TURNS = 100;
    /** Cooldown given to a robot that just launched a bomb. */
    public static final int BOMB_COOLDOWN = 8;
    /** Stun given to the robots on the impact square of an explosion. */
    public static final int STUN_DURATION = 3;
    /** Cooldown given to a robot that just dashed. */
    public static final int DASH_COOLDOWN = 2;
    /** Most squares a dash covers. */
    public static final int DASH_RANGE = 4;
    /** Most squares a painter's dash covers, a wall it jumps over included (a painter dash never tackles). */
    public static final int PAINTER_DASH_RANGE = 2;
    /** Cooldown given to a painter that just dashed. */
    public static final int PAINTER_DASH_COOLDOWN = 7;
    /** Stun given to an enemy robot tackled by a dash. */
    public static final int TACKLE_STUN = 1;
    /** Cooldown given to a robot that just swapped places with its painter. */
    public static final int SWAP_COOLDOWN = 6;
    /** Squares rolled by a bomb each turn, one per sub-step. */
    public static final int BOMB_SPEED = 2;
    /** Smallest fuse a BOMB command may give. */
    public static final int MIN_FUSE = 1;
    /** Fuse of a bomb that rolls until it hits something (also its value in the protocol). */
    public static final int NO_FUSE = -1;

    private Rules() {
    }

    /** Most squares a robot of this role covers with one dash. */
    public static int dashRange(Role role) {
        return role == Role.PAINTER ? PAINTER_DASH_RANGE : DASH_RANGE;
    }

    /** Cooldown given to a robot of this role that just dashed. */
    public static int dashCooldown(Role role) {
        return role == Role.PAINTER ? PAINTER_DASH_COOLDOWN : DASH_COOLDOWN;
    }

    /** Team of a player: 0 for players 0 and 2, 1 for players 1 and 3. */
    public static int team(int player) {
        return player % 2;
    }

    public static boolean sameTeam(int player1, int player2) {
        return team(player1) == team(player2);
    }

    /** The team a team plays against. */
    public static int opposingTeam(int team) {
        return 1 - team;
    }

    /**
     * Owner of a robot or bomb as sent to the reader: 0 the reader, 1 the reader's ally, 2 the
     * enemy whose spawns mirror the reader's (its counterpart, same role), 3 the other enemy (the
     * ally's role). So owners 0 and 2 have the reader's role, owners 1 and 3 the other one.
     */
    public static int relativeOwner(int reader, int owner) {
        switch (reader ^ owner) {
            case 0:
                return 0;
            case 2:
                return 1;
            case 1:
                return 2;
            default:
                return 3;
        }
    }
}
