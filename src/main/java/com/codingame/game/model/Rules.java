package com.codingame.game.model;

/** Constants of the game rules shared by every league (docs/DESIGN.md section 3). */
public final class Rules {

    /** Always 4 players: team 0 = players 0 and 2, team 1 = players 1 and 3. */
    public static final int PLAYER_COUNT = 4;
    public static final int TEAM_COUNT = 2;
    public static final int MAX_TURNS = 100;
    /** Cooldown given to a robot that just launched a bomb. */
    public static final int BOMB_COOLDOWN = 5;
    /** Stun given to the robots on the impact square of an explosion. */
    public static final int STUN_DURATION = 2;
    /** Squares rolled by a bomb each turn, one per sub-step. */
    public static final int BOMB_SPEED = 2;
    /** Smallest fuse a BOMB command may give. */
    public static final int MIN_FUSE = 1;
    /** Fuse of a bomb that rolls until it hits something (also its value in the protocol). */
    public static final int NO_FUSE = -1;

    private Rules() {
    }

    /** Team of a player: 0 for players 0 and 2, 1 for players 1 and 3. */
    public static int team(int player) {
        return player % 2;
    }

    /** The other player of the same team. */
    public static int ally(int player) {
        return player ^ 2;
    }

    /** The enemy whose spawns are the mirror image of the player's spawns. */
    public static int counterpart(int player) {
        return player ^ 1;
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
     * enemy whose spawns mirror the reader's (its counterpart), 3 the other enemy.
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
