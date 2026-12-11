package com.codingame.game.model.event;

import com.codingame.game.model.Point;
import java.util.List;

/** A robot picked up a paint bomb, which exploded around it. */
public final class Explosion {

    private final int bombId;
    private final int robotId;
    private final int player;
    private final Point center;
    private final List<Point> area;
    private final List<Point> painted;

    public Explosion(int bombId, int robotId, int player, Point center, List<Point> area, List<Point> painted) {
        this.bombId = bombId;
        this.robotId = robotId;
        this.player = player;
        this.center = center;
        this.area = List.copyOf(area);
        this.painted = List.copyOf(painted);
    }

    public int getBombId() {
        return bombId;
    }

    public int getRobotId() {
        return robotId;
    }

    /** Owner of the robot, whose colour the bomb spreads. */
    public int getPlayer() {
        return player;
    }

    public Point getCenter() {
        return center;
    }

    /** Every non-wall square in the blast radius, by increasing distance from the center. */
    public List<Point> getArea() {
        return area;
    }

    /** Squares of the area whose colour changed because of this bomb. */
    public List<Point> getPainted() {
        return painted;
    }
}
