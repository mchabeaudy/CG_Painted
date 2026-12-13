package com.codingame.game.model.event;

import com.codingame.game.model.Point;

/** An attacker and a painter robot of its team exchanged their squares. */
public final class SwapEvent {

    private final int attackerRobotId;
    private final int painterRobotId;
    private final Point attackerFrom;
    private final Point painterFrom;

    public SwapEvent(int attackerRobotId, int painterRobotId, Point attackerFrom, Point painterFrom) {
        this.attackerRobotId = attackerRobotId;
        this.painterRobotId = painterRobotId;
        this.attackerFrom = attackerFrom;
        this.painterFrom = painterFrom;
    }

    public int getAttackerRobotId() {
        return attackerRobotId;
    }

    public int getPainterRobotId() {
        return painterRobotId;
    }

    /** Square of the attacker before the swap (where the painter now stands). */
    public Point getAttackerFrom() {
        return attackerFrom;
    }

    /** Square of the painter before the swap (where the attacker now stands). */
    public Point getPainterFrom() {
        return painterFrom;
    }
}
