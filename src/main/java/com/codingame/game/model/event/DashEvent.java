package com.codingame.game.model.event;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;

/**
 * A robot dashed: it slid in a straight line from {@code from} to {@code to} (the same square when
 * it was blocked at once). When an attacker stopped against an enemy robot, that robot is tackled
 * (a painter's dash never tackles).
 */
public final class DashEvent {

    /** Value of {@link #getTackledRobotId()} when nobody was tackled. */
    public static final int NO_ROBOT = -1;

    private final int robotId;
    private final Point from;
    private final Point to;
    private final Direction direction;
    private final int tackledRobotId;

    public DashEvent(int robotId, Point from, Point to, Direction direction, int tackledRobotId) {
        this.robotId = robotId;
        this.from = from;
        this.to = to;
        this.direction = direction;
        this.tackledRobotId = tackledRobotId;
    }

    public int getRobotId() {
        return robotId;
    }

    public Point getFrom() {
        return from;
    }

    public Point getTo() {
        return to;
    }

    public Direction getDirection() {
        return direction;
    }

    /** Number of squares covered (0 to the dash range of the robot's role). */
    public int getLength() {
        return from.manhattan(to);
    }

    /** The enemy robot the dash stopped against, {@link #NO_ROBOT} if none. */
    public int getTackledRobotId() {
        return tackledRobotId;
    }

    public boolean isTackle() {
        return tackledRobotId != NO_ROBOT;
    }
}
