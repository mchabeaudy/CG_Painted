package com.codingame.game.model.event;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;

/** A robot tried to walk one square. When the move failed, the robot bumps and stays at {@code from}. */
public final class MoveEvent {

    private final int robotId;
    private final Point from;
    private final Point to;
    private final Direction direction;
    private final boolean blocked;

    public MoveEvent(int robotId, Point from, Direction direction, boolean blocked) {
        this.robotId = robotId;
        this.from = from;
        this.direction = direction;
        this.blocked = blocked;
        this.to = blocked ? from : from.add(direction);
    }

    public int getRobotId() {
        return robotId;
    }

    public Point getFrom() {
        return from;
    }

    /** Square reached by walking, {@code from} when blocked. Portals are reported separately. */
    public Point getTo() {
        return to;
    }

    /** Direction of the step, also the direction of the bump when blocked. */
    public Direction getDirection() {
        return direction;
    }

    /** True when the robot could not move (wall, edge, other robot, conflict). */
    public boolean isBlocked() {
        return blocked;
    }
}
