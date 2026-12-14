package com.codingame.game.model.event;

import com.codingame.game.model.Point;

/** A painter robot claimed a square: the one it stands on at the end of the turn, or one of its dash trail. */
public final class PaintEvent {

    private final int robotId;
    private final int player;
    private final Point point;
    private final boolean painted;

    public PaintEvent(int robotId, int player, Point point, boolean painted) {
        this.robotId = robotId;
        this.player = player;
        this.point = point;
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

    /**
     * True when the square took the player's colour (false: it already had it, or the other team
     * claimed it too).
     */
    public boolean isPainted() {
        return painted;
    }
}
