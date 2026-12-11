package com.codingame.game.model.event;

import com.codingame.game.model.Point;

/** A robot walked into a portal and was transported to the linked one. */
public final class PortalJump {

    private final int robotId;
    private final Point entrance;
    private final Point exit;

    public PortalJump(int robotId, Point entrance, Point exit) {
        this.robotId = robotId;
        this.entrance = entrance;
        this.exit = exit;
    }

    public int getRobotId() {
        return robotId;
    }

    public Point getEntrance() {
        return entrance;
    }

    public Point getExit() {
        return exit;
    }
}
