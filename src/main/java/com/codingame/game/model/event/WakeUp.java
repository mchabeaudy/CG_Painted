package com.codingame.game.model.event;

/** At the end of the turn, a stunned robot next to an active ally had its stun reduced by 1. */
public final class WakeUp {

    private final int robotId;
    private final int helperRobotId;
    private final int stunLeft;

    public WakeUp(int robotId, int helperRobotId, int stunLeft) {
        this.robotId = robotId;
        this.helperRobotId = helperRobotId;
        this.stunLeft = stunLeft;
    }

    public int getRobotId() {
        return robotId;
    }

    /** An adjacent, not stunned robot of the same team (the first one in id order). */
    public int getHelperRobotId() {
        return helperRobotId;
    }

    /** Stun of the robot after the wake-up. */
    public int getStunLeft() {
        return stunLeft;
    }
}
