package com.codingame.game.model.event;

import com.codingame.game.model.Point;

/** A bomb rolled one square during a sub-step (1 or 2) of the bomb phase. */
public final class BombMove {

    private final int bombId;
    private final int subStep;
    private final Point from;
    private final Point to;

    public BombMove(int bombId, int subStep, Point from, Point to) {
        this.bombId = bombId;
        this.subStep = subStep;
        this.from = from;
        this.to = to;
    }

    public int getBombId() {
        return bombId;
    }

    /** 1 or 2. */
    public int getSubStep() {
        return subStep;
    }

    public Point getFrom() {
        return from;
    }

    public Point getTo() {
        return to;
    }
}
