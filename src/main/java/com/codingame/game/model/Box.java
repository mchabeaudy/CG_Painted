package com.codingame.game.model;

/**
 * A crate that robots can push or pull. Blocks robots and teleport exits.
 */
public class Box {

    private final int id;
    private Point position;

    public Box(int id, Point position) {
        this.id = id;
        this.position = position;
    }

    public int getId() {
        return id;
    }

    public Point getPosition() {
        return position;
    }

    public void setPosition(Point position) {
        this.position = position;
    }

    public String toInputLine() {
        return position.getX() + " " + position.getY();
    }
}
