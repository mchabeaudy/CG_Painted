package com.codingame.game.model.event;

import com.codingame.game.model.Cell;
import com.codingame.game.model.Point;

/** A square whose colour is different at the end of the turn. */
public final class SquareChange {

    private final Point point;
    private final Cell before;
    private final Cell after;

    public SquareChange(Point point, Cell before, Cell after) {
        this.point = point;
        this.before = before;
        this.after = after;
    }

    public Point getPoint() {
        return point;
    }

    public Cell getBefore() {
        return before;
    }

    public Cell getAfter() {
        return after;
    }
}
