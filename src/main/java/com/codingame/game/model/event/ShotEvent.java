package com.codingame.game.model.event;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import java.util.List;

/** A robot shot paint in a direction. */
public final class ShotEvent {

    /** Value of {@link #getHitRobotId()} when no robot was hit. */
    public static final int NO_ROBOT = -1;

    private final int robotId;
    private final int player;
    private final Point from;
    private final Direction direction;
    private final List<Point> path;
    private final List<Point> painted;
    private final int hitRobotId;
    private final boolean stun;

    public ShotEvent(int robotId, int player, Point from, Direction direction, List<Point> path,
            List<Point> painted, int hitRobotId, boolean stun) {
        this.robotId = robotId;
        this.player = player;
        this.from = from;
        this.direction = direction;
        this.path = List.copyOf(path);
        this.painted = List.copyOf(painted);
        this.hitRobotId = hitRobotId;
        this.stun = stun;
    }

    public int getRobotId() {
        return robotId;
    }

    /** Owner of the shooter. */
    public int getPlayer() {
        return player;
    }

    /** Square of the shooter (after movement). */
    public Point getFrom() {
        return from;
    }

    public Direction getDirection() {
        return direction;
    }

    /** Squares reached by the paint, from the closest to the farthest. May be empty (wall in front). */
    public List<Point> getPath() {
        return path;
    }

    /** Squares of the path whose colour changed because of this shot. */
    public List<Point> getPainted() {
        return painted;
    }

    /** Robot standing on the last square of the path, {@link #NO_ROBOT} if none. */
    public int getHitRobotId() {
        return hitRobotId;
    }

    public boolean hasHitRobot() {
        return hitRobotId != NO_ROBOT;
    }

    /** True when the robot hit is an enemy, which is stunned. */
    public boolean isStun() {
        return stun;
    }
}
