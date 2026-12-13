package com.codingame.game.model;

/**
 * A rolling bomb: it rolls {@link Rules#BOMB_SPEED} squares per turn in its direction until it
 * explodes. Only the bomb phase ({@link BombPhase}) changes it.
 */
public final class Bomb {

    private final int id;
    private final int owner;
    private Point position;
    private final Direction direction;
    private int fuse;

    /** @param fuse squares left to roll before it explodes by itself, {@link Rules#NO_FUSE} for none */
    public Bomb(int id, int owner, Point position, Direction direction, int fuse) {
        this.id = id;
        this.owner = owner;
        this.position = position;
        this.direction = direction;
        this.fuse = fuse;
    }

    /** Unique id, in order of launch (lets the viewer match bombs and sprites). */
    public int getId() {
        return id;
    }

    /** Player whose colour the explosion spreads: the launcher's. */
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

    /** Squares left to roll before it explodes by itself, {@link Rules#NO_FUSE} for none. */
    public int getFuse() {
        return fuse;
    }

    /** Square the bomb enters on its next roll. */
    Point next() {
        return position.add(direction);
    }

    /** Rolls one square forward to {@code destination} (the next square, or a portal exit); a lit fuse burns one square. */
    void roll(Point destination) {
        position = destination;
        if (fuse != Rules.NO_FUSE) {
            fuse--;
        }
    }

    /** True when the bomb has rolled as many squares as its fuse. */
    boolean isFuseSpent() {
        return fuse == 0;
    }

    /**
     * Input line for the given player: {@code bombId owner x y direction fuse}. The fuse of a bomb of the
     * other team is hidden: it reads {@link Rules#NO_FUSE}, as for a bomb without fuse.
     */
    public String toInputLine(int reader) {
        int visibleFuse = Rules.sameTeam(reader, owner) ? fuse : Rules.NO_FUSE;
        return id + " " + Rules.relativeOwner(reader, owner) + " " + position + " " + direction.getLetter() + " "
                + visibleFuse;
    }
}
