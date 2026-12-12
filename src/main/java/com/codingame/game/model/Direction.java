package com.codingame.game.model;

import java.util.Locale;
import java.util.Optional;

/**
 * The four cardinal directions. (0,0) is the upper left corner of the board, so UP decreases y.
 */
public enum Direction {
    UP(0, -1, "t"),
    DOWN(0, 1, "b"),
    LEFT(-1, 0, "l"),
    RIGHT(1, 0, "r");

    private final int dx;
    private final int dy;
    private final String spriteSuffix;

    Direction(int dx, int dy, String spriteSuffix) {
        this.dx = dx;
        this.dy = dy;
        this.spriteSuffix = spriteSuffix;
    }

    public int getDx() {
        return dx;
    }

    public int getDy() {
        return dy;
    }

    /** Letter sent to the players for a rolling bomb: U, D, L or R. */
    public char getLetter() {
        return name().charAt(0);
    }

    public Direction opposite() {
        switch (this) {
            case UP:
                return DOWN;
            case DOWN:
                return UP;
            case LEFT:
                return RIGHT;
            case RIGHT:
            default:
                return LEFT;
        }
    }

    /** The two directions perpendicular to this one. */
    public Direction[] perpendiculars() {
        return dx == 0 ? new Direction[] {LEFT, RIGHT} : new Direction[] {UP, DOWN};
    }

    /** Direction of a step from a square to an orthogonally adjacent one, null if not adjacent. */
    public static Direction between(Point from, Point to) {
        for (Direction d : values()) {
            if (from.add(d).equals(to)) {
                return d;
            }
        }
        return null;
    }

    /** Suffix used by the robot sprites: robot-01-t.png, robot-01-r.png... */
    public String getSpriteSuffix() {
        return spriteSuffix;
    }

    /** Case insensitive parsing, returns empty for anything that is not one of the 4 directions. */
    public static Optional<Direction> fromString(String value) {
        if (value == null) {
            return Optional.empty();
        }
        String upper = value.toUpperCase(Locale.ROOT);
        for (Direction d : values()) {
            if (d.name().equals(upper)) {
                return Optional.of(d);
            }
        }
        return Optional.empty();
    }
}
