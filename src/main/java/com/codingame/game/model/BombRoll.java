package com.codingame.game.model;

import com.codingame.game.model.event.Explosion;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.stream.Collectors;

/**
 * One rolling sub-step of the bomb phase, part 1: which bombs collide before anything moves
 * (rules 1 to 3 of {@link BombPhase#roll}; docs/DESIGN.md section 3, bomb sub-steps). Pure
 * computation: it only reads the bombs and returns where and why each colliding bomb explodes.
 */
final class BombRoll {

    /** Where and why a bomb explodes during a sub-step. */
    record Impact(Point at, Explosion.Cause cause) {
    }

    private final Board board;
    private final Map<Point, Point> portalExits;
    private final List<Bomb> rolling;
    private final Map<Bomb, Impact> impacts = new LinkedHashMap<>();

    private BombRoll(Board board, Map<Point, Point> portalExits, List<Bomb> rolling) {
        this.board = board;
        this.portalExits = portalExits;
        this.rolling = rolling;
    }

    /**
     * Resolves the collisions of the bombs that roll this sub-step.
     *
     * @param rolling the bombs on the board
     * @return the impact of every bomb that explodes before moving, in resolution order
     */
    static Map<Bomb, Impact> collisions(Board board, Map<Point, Point> portalExits, List<Bomb> rolling) {
        BombRoll roll = new BombRoll(board, portalExits, List.copyOf(rolling));
        roll.findBombsExplodingInPlace(roll.rolling);
        roll.findBombsEnteringATakenSquare(roll.rolling.stream()
                .filter(b -> !roll.impacts.containsKey(b)).collect(Collectors.toList()));
        return roll.impacts;
    }

    /** Square where the bomb ends its sub-step: the square ahead, or the linked portal if that one is a portal. */
    static Point destination(Map<Point, Point> portalExits, Bomb bomb) {
        return portalExits.getOrDefault(bomb.next(), bomb.next());
    }

    private Point destination(Bomb bomb) {
        return destination(portalExits, bomb);
    }

    /** Rules 1 and 2: a wall ahead, or two bombs crossing each other. */
    private void findBombsExplodingInPlace(List<Bomb> bombs) {
        for (Bomb bomb : bombs) {
            if (!board.isWalkable(bomb.next())) {
                impacts.put(bomb, new Impact(bomb.getPosition(), Explosion.Cause.WALL));
            }
        }
        for (Bomb a : bombs) {
            for (Bomb b : bombs) {
                boolean crossing = a != b && destination(a).equals(b.getPosition()) && destination(b).equals(a.getPosition());
                if (crossing && !impacts.containsKey(a) && !impacts.containsKey(b)) {
                    impacts.put(a, new Impact(a.getPosition(), Explosion.Cause.BOMB));
                    impacts.put(b, new Impact(b.getPosition(), Explosion.Cause.BOMB));
                }
            }
        }
    }

    /**
     * Rule 3: entering the square of a bomb that explodes in place, or the same square as another
     * bomb.
     *
     * @param bombs the bombs that are still rolling after rules 1 and 2
     */
    private void findBombsEnteringATakenSquare(List<Bomb> bombs) {
        Map<Point, Bomb> staying = new LinkedHashMap<>();
        impacts.forEach((bomb, impact) -> staying.put(impact.at(), bomb));
        Map<Point, Long> entering = bombs.stream()
                .collect(Collectors.groupingBy(this::destination, Collectors.counting()));
        for (Bomb bomb : bombs) {
            Point next = destination(bomb);
            if (staying.containsKey(next) || entering.get(next) > 1) {
                impacts.put(bomb, new Impact(next, Explosion.Cause.BOMB));
            }
        }
    }
}
