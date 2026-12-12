package com.codingame.game.model;

/** A rolling bomb: it moves {@link Rules#BOMB_SPEED} squares per turn in its direction. */
public final class Bomb {

    /** Fuse of a bomb that rolls until it hits something. */
    public static final int NO_FUSE = -1;

    private final int id;
    private final int owner;
    private final Point position;
    private final Direction direction;
    private final int fuse;

    /** @param fuse squares left to roll before it explodes by itself, {@link #NO_FUSE} for none */
    public Bomb(int id, int owner, Point position, Direction direction, int fuse) {
        this.id = id;
        this.owner = owner;
        this.position = position;
        this.direction = direction;
        this.fuse = fuse;
    }

    public Bomb(int id, int owner, Point position, Direction direction) {
        this(id, owner, position, direction, NO_FUSE);
    }

    /** Unique id, in order of launch (lets the viewer match bombs and sprites). */
    public int getId() {
        return id;
    }

    /** Player whose colour the explosion spreads: the launcher, or the last robot that relayed it. */
    public int getOwner() {
        return owner;
    }

    public Point getPosition() {
        return position;
    }

    public Direction getDirection() {
        return direction;
    }

    /** Squares left to roll before it explodes by itself, {@link #NO_FUSE} for none. */
    public int getFuse() {
        return fuse;
    }

    /** Input line for the given player: {@code bombId owner x y direction fuse}. */
    public String toInputLine(int reader) {
        return id + " " + Rules.relativeOwner(reader, owner) + " " + position + " " + direction.getLetter() + " "
                + fuse;
    }
}
