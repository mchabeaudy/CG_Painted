package com.codingame.game.model;

/**
 * Content of a board square: a wall, a neutral square or a square painted by one of the two
 * players.
 */
public enum Cell {
    WALL,
    NEUTRAL,
    PLAYER0,
    PLAYER1;

    /** The cell painted by the given player (0 or 1). */
    public static Cell ofPlayer(int player) {
        switch (player) {
            case 0:
                return PLAYER0;
            case 1:
                return PLAYER1;
            default:
                throw new IllegalArgumentException("Unknown player " + player);
        }
    }

    public boolean isPaintable() {
        return this != WALL;
    }

    /** Index of the player who painted this square, -1 for walls and neutral squares. */
    public int getOwner() {
        switch (this) {
            case PLAYER0:
                return 0;
            case PLAYER1:
                return 1;
            default:
                return -1;
        }
    }

    public boolean isOwnedBy(int player) {
        return getOwner() == player;
    }

    /**
     * Character sent to a player: '#' wall, '.' neutral, '0' painted by the reader, '1' painted by
     * the reader's opponent.
     */
    public char toInputChar(int reader) {
        switch (this) {
            case WALL:
                return '#';
            case NEUTRAL:
                return '.';
            default:
                return getOwner() == reader ? '0' : '1';
        }
    }
}
