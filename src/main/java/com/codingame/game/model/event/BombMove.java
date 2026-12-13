package com.codingame.game.model.event;

import com.codingame.game.model.Point;

/**
 * A bomb rolled one square during a sub-step (1 or 2) of the bomb phase. When it entered a portal,
 * {@link #getEntry()} is the portal square it rolled onto and {@link #getTo()} the linked portal
 * square it was moved to at once (same direction); otherwise the entry is null.
 */
public final class BombMove {

    private final int bombId;
    private final int subStep;
    private final Point from;
    private final Point to;
    private final Point entry;

    public BombMove(int bombId, int subStep, Point from, Point to) {
        this(bombId, subStep, from, null, to);
    }

    public BombMove(int bombId, int subStep, Point from, Point entry, Point to) {
        this.entry = entry;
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

    /** Portal square the bomb rolled onto before being teleported to {@link #getTo()}, null if it did not use a portal. */
    public Point getEntry() {
        return entry;
    }

    public boolean isPortalJump() {
        return entry != null;
    }
}
