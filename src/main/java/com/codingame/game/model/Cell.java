package com.codingame.game.model;

/**
 * Content of a board square, with the character sent to the players.
 */
public enum Cell {
    WALL('x'),
    NEUTRAL('.'),
    TEAM1('1'),
    TEAM2('2');

    private final char display;

    Cell(char display) {
        this.display = display;
    }

    public char getDisplay() {
        return display;
    }

    public boolean isPaintable() {
        return this != WALL;
    }

    /** Team owning this square, 0 if none. */
    public int getTeam() {
        switch (this) {
            case TEAM1:
                return 1;
            case TEAM2:
                return 2;
            default:
                return 0;
        }
    }

    public static Cell ofTeam(int team) {
        switch (team) {
            case 1:
                return TEAM1;
            case 2:
                return TEAM2;
            default:
                throw new IllegalArgumentException("Unknown team " + team);
        }
    }
}
