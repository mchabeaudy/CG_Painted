package com.codingame.game.model.event;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;

/**
 * A bomb rolled onto a robot of its owner's team that ordered BOMB: instead of exploding it stops
 * on that square for the rest of the turn (no further {@link BombMove} this turn), now belongs to
 * the robot's owner, and starts rolling in the robot's direction on the next turn.
 */
public final class BombRelay {

    private final int bombId;
    private final int subStep;
    private final int robotId;
    private final Point at;
    private final int previousOwner;
    private final int newOwner;
    private final Direction direction;
    private final int fuse;

    public BombRelay(int bombId, int subStep, int robotId, Point at, int previousOwner, int newOwner,
            Direction direction, int fuse) {
        this.bombId = bombId;
        this.subStep = subStep;
        this.robotId = robotId;
        this.at = at;
        this.previousOwner = previousOwner;
        this.newOwner = newOwner;
        this.direction = direction;
        this.fuse = fuse;
    }

    /** New fuse given by the relayer, -1 for none. */
    public int getFuse() {
        return fuse;
    }

    public int getBombId() {
        return bombId;
    }

    /** Sub-step during which the bomb entered the relayer's square (1 or 2). */
    public int getSubStep() {
        return subStep;
    }

    public int getRobotId() {
        return robotId;
    }

    public Point getAt() {
        return at;
    }

    public int getPreviousOwner() {
        return previousOwner;
    }

    public int getNewOwner() {
        return newOwner;
    }

    /** New rolling direction, used from the next turn. */
    public Direction getDirection() {
        return direction;
    }
}
