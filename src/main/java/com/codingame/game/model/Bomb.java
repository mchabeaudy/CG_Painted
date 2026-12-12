package com.codingame.game.model;

/**
 * A rolling bomb: it rolls {@link Rules#BOMB_SPEED} squares per turn in its direction until it
 * explodes. Only the bomb phase ({@link BombPhase}) changes it.
 */
public final class Bomb {

    /** Fuse of a bomb that rolls until it hits something. */
    public static final int NO_FUSE = Rules.NO_FUSE;

    private final int id;
    private int owner;
    private Point position;
    private Direction direction;
    private int fuse;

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

    public int getTeam() {
        return Rules.team(owner);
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

    /** Square the bomb enters on its next roll. */
    Point next() {
        return position.add(direction);
    }

    /** Rolls one square forward; a lit fuse burns one square. */
    void roll() {
        position = next();
        if (fuse != NO_FUSE) {
            fuse--;
        }
    }

    /** True when the bomb has rolled as many squares as its fuse. */
    boolean isFuseSpent() {
        return fuse == 0;
    }

    /** A relay: the bomb now belongs to the relayer's player, with a new direction and fuse. */
    void relay(int newOwner, Direction newDirection, int newFuse) {
        owner = newOwner;
        direction = newDirection;
        fuse = newFuse;
    }

    /** Input line for the given player: {@code bombId owner x y direction fuse}. */
    public String toInputLine(int reader) {
        return id + " " + Rules.relativeOwner(reader, owner) + " " + position + " " + direction.getLetter() + " "
                + fuse;
    }
}
