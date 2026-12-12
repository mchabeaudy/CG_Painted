package com.codingame.game.model.event;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;

/**
 * A robot launched a new bomb on its own square. The bomb stays there for the rest of the turn (no
 * {@link BombMove} on the launch turn) and starts rolling on the next turn.
 */
public final class BombLaunch {

    private final int bombId;
    private final int robotId;
    private final int player;
    private final Point from;
    private final Direction direction;
    private final int fuse;

    public BombLaunch(int bombId, int robotId, int player, Point from, Direction direction, int fuse) {
        this.bombId = bombId;
        this.robotId = robotId;
        this.player = player;
        this.from = from;
        this.direction = direction;
        this.fuse = fuse;
    }

    public int getBombId() {
        return bombId;
    }

    public int getRobotId() {
        return robotId;
    }

    public int getPlayer() {
        return player;
    }

    public Point getFrom() {
        return from;
    }

    public Direction getDirection() {
        return direction;
    }

    /** Squares the bomb will roll before exploding by itself, {@code Rules.NO_FUSE} for none. */
    public int getFuse() {
        return fuse;
    }
}
