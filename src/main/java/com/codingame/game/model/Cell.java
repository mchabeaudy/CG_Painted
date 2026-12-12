package com.codingame.game.model;

/**
 * Content of a board square: a wall, a neutral square or a square painted by one of the four
 * players.
 */
public enum Cell {
    WALL,
    NEUTRAL,
    PLAYER0,
    PLAYER1,
    PLAYER2,
    PLAYER3;

    private static final Cell[] PLAYERS = {PLAYER0, PLAYER1, PLAYER2, PLAYER3};

    /** The cell painted by the given player (0 to 3). */
    public static Cell ofPlayer(int player) {
        if (player < 0 || player >= PLAYERS.length) {
            throw new IllegalArgumentException("Unknown player " + player);
        }
        return PLAYERS[player];
    }

    public boolean isPaintable() {
        return this != WALL;
    }

    /** Index of the player who painted this square, -1 for walls and neutral squares. */
    public int getOwner() {
        return ordinal() >= PLAYER0.ordinal() ? ordinal() - PLAYER0.ordinal() : -1;
    }

    /** Team of the player who painted this square, -1 for walls and neutral squares. */
    public int getTeam() {
        int owner = getOwner();
        return owner < 0 ? -1 : Rules.team(owner);
    }

    public boolean isOwnedBy(int player) {
        return getOwner() == player;
    }

    public boolean isOwnedByTeam(int team) {
        return getTeam() == team;
    }

    /**
     * Character sent to a player: '#' wall, '.' neutral, '0' painted by the reader's team, '1'
     * painted by the opposing team.
     */
    public char toInputChar(int reader) {
        switch (this) {
            case WALL:
                return '#';
            case NEUTRAL:
                return '.';
            default:
                return getTeam() == Rules.team(reader) ? '0' : '1';
        }
    }
}
