package com.codingame.game.model.event;

import com.codingame.game.model.Point;

/**
 * A square claimed by a PAINT command: the robot's own square, or a duo paint bonus square (the
 * far side of a pair of allied robots painting side by side).
 */
public final class PaintEvent {

    /** Value of {@link #getPartnerRobotId()} for the robot's own square. */
    public static final int NO_PARTNER = -1;

    private final int robotId;
    private final int player;
    private final Point point;
    private final int partnerRobotId;
    private final boolean painted;

    public PaintEvent(int robotId, int player, Point point, int partnerRobotId, boolean painted) {
        this.robotId = robotId;
        this.player = player;
        this.point = point;
        this.partnerRobotId = partnerRobotId;
        this.painted = painted;
    }

    public int getRobotId() {
        return robotId;
    }

    /** Owner of the robot, whose colour is claimed. */
    public int getPlayer() {
        return player;
    }

    public Point getPoint() {
        return point;
    }

    /** The allied robot of a duo paint, {@link #NO_PARTNER} for the robot's own square. */
    public int getPartnerRobotId() {
        return partnerRobotId;
    }

    public boolean isDuo() {
        return partnerRobotId != NO_PARTNER;
    }

    /** True when the square took the player's colour (false: conflict or already that colour). */
    public boolean isPainted() {
        return painted;
    }
}
