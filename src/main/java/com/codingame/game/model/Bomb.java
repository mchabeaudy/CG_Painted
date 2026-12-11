package com.codingame.game.model;

/** A paint bomb lying on the board, picked up by the first robot stepping on it. */
public final class Bomb {

    private final int id;
    private final Point position;

    public Bomb(int id, Point position) {
        this.id = id;
        this.position = position;
    }

    /** Unique id, in order of appearance (lets the viewer match bombs and sprites). */
    public int getId() {
        return id;
    }

    public Point getPosition() {
        return position;
    }
}
