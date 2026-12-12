package com.codingame.game.model.event;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import java.util.List;

/**
 * A rolling bomb exploded: its T-shaped cone (impact square, the square behind it and the two
 * squares beside that one) takes the owner's colour, and robots on the impact square are stunned.
 */
public final class Explosion {

    /** Why the bomb exploded. */
    public enum Cause {
        /** The next square was a wall or the edge: it exploded on its current square. */
        WALL,
        /** It entered a square with a robot, or a robot of the other team walked onto it. */
        ROBOT,
        /** It met another bomb: same square, crossing, or a bomb resting on a relayer's square. */
        BOMB,
        /** It rolled as many squares as its fuse. */
        FUSE
    }

    private final int bombId;
    private final int player;
    private final int subStep;
    private final Point impact;
    private final Direction direction;
    private final Cause cause;
    private final List<Point> cone;
    private final List<Point> painted;
    private final List<Integer> stunnedRobotIds;

    public Explosion(int bombId, int player, int subStep, Point impact, Direction direction, Cause cause,
            List<Point> cone, List<Point> painted, List<Integer> stunnedRobotIds) {
        this.bombId = bombId;
        this.player = player;
        this.subStep = subStep;
        this.impact = impact;
        this.direction = direction;
        this.cause = cause;
        this.cone = List.copyOf(cone);
        this.painted = List.copyOf(painted);
        this.stunnedRobotIds = List.copyOf(stunnedRobotIds);
    }

    public int getBombId() {
        return bombId;
    }

    /** Owner of the bomb, whose colour the explosion spreads. */
    public int getPlayer() {
        return player;
    }

    /**
     * When it exploded: 0 before rolling (a robot of the other team walked onto the bomb), 1 or 2
     * during the corresponding sub-step.
     */
    public int getSubStep() {
        return subStep;
    }

    public Point getImpact() {
        return impact;
    }

    /** Travel direction of the bomb; the cone points the other way. */
    public Direction getDirection() {
        return direction;
    }

    public Cause getCause() {
        return cause;
    }

    /** Non-wall squares of the cone, impact square first. */
    public List<Point> getCone() {
        return cone;
    }

    /** Squares of the cone whose colour changed to the owner's colour. */
    public List<Point> getPainted() {
        return painted;
    }

    /** Robots standing on the impact square, stunned for {@code STUN_DURATION} turns. */
    public List<Integer> getStunnedRobotIds() {
        return stunnedRobotIds;
    }
}
