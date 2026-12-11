package com.codingame.game.model;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Simultaneous painting: squares claimed by both players in the same batch keep their previous
 * colour.
 */
final class PaintBatch {

    private static final int CONFLICT = -1;

    private final Map<Point, Integer> claims = new LinkedHashMap<>();

    void claim(Point p, int player) {
        claims.merge(p, player, (previous, current) -> previous.equals(current) ? previous : CONFLICT);
    }

    /** Paints the board and returns the squares whose colour changed. */
    Set<Point> applyTo(Board board) {
        Set<Point> changed = new LinkedHashSet<>();
        for (Map.Entry<Point, Integer> claim : claims.entrySet()) {
            int player = claim.getValue();
            Point p = claim.getKey();
            if (player != CONFLICT && !board.get(p).isOwnedBy(player)) {
                board.set(p, Cell.ofPlayer(player));
                changed.add(p);
            }
        }
        return changed;
    }
}
