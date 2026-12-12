package com.codingame.game.model;

/**
 * A rolling bomb: it rolls {@link Rules#BOMB_SPEED} squares per turn in its direction until it
 * explodes. Only the bomb phase ({@link BombPhase}) changes it.
 */
public final class Bomb {

    private final int id;
    private int owner;
    private Point position;
    private Direction direction;
    private int fuse;
    /** Amplifier variant only ({@link RuleOptions}): charge level and number of teammates passed. */
    private int charge;
    private int passes;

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

    /** Squares left to roll before it explodes by itself, {@link Rules#NO_FUSE} for none. */
    public int getFuse() {
        return fuse;
    }

    /** Charge level of the amplifier variant (0 in the rules of the game). */
    public int getCharge() {
        return charge;
    }

    /** Teammates the bomb passed through (amplifier variant). */
    public int getPasses() {
        return passes;
    }

    /** Amplifier variant: the bomb passed through a teammate. */
    void pass(int maxCharge) {
        passes++;
        charge = Math.min(maxCharge, charge + 1);
    }

    /** Square the bomb enters on its next roll. */
    Point next() {
        return position.add(direction);
    }

    /** Rolls one square forward; a lit fuse burns one square. */
    void roll() {
        position = next();
        if (fuse != Rules.NO_FUSE) {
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
