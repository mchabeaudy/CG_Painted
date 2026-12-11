package com.codingame.game.map;

import com.codingame.game.model.Point;

/** How a map is made fair: the opponent side is the image of your side. */
public enum Symmetry {
    /** Left/right mirror: (x, y) -> (w-1-x, y). */
    MIRROR_X,
    /** Point symmetry around the centre: (x, y) -> (w-1-x, h-1-y). */
    ROTATE_180;

    public Point apply(Point p, int width, int height) {
        switch (this) {
            case MIRROR_X:
                return Point.of(width - 1 - p.getX(), p.getY());
            case ROTATE_180:
            default:
                return Point.of(width - 1 - p.getX(), height - 1 - p.getY());
        }
    }
}
