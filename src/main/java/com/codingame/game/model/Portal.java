package com.codingame.game.model;

/**
 * One end of a pair of portals: a robot entering {@link #getPosition()} is transported to
 * {@link #getExit()}, the position of the linked portal.
 */
public final class Portal {

    private final Point position;
    private final Point exit;

    public Portal(Point position, Point exit) {
        this.position = position;
        this.exit = exit;
    }

    public Point getPosition() {
        return position;
    }

    public Point getExit() {
        return exit;
    }

    /** Line of the initialization input: {@code x y linkedX linkedY}. */
    public String toInputLine() {
        return position + " " + exit;
    }
}
