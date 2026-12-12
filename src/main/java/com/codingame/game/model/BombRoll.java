package com.codingame.game.model;

import com.codingame.game.model.event.Explosion;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Set;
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
    private final List<Bomb> rolling;
    /** Bombs stopped by a relay: they stay on their square for the rest of the turn. */
    private final Set<Bomb> stopped;
    private final Map<Bomb, Impact> impacts = new LinkedHashMap<>();

    private BombRoll(Board board, List<Bomb> rolling, Set<Bomb> stopped) {
        this.board = board;
        this.rolling = rolling;
        this.stopped = stopped;
    }

    /**
     * Resolves the collisions of the bombs that roll this sub-step.
     *
     * @param rolling the bombs that are not stopped
     * @param stopped the bombs stopped by a relay (a bomb entering one of them explodes with it)
     * @return the impact of every bomb that explodes before moving, in resolution order
     */
    static Map<Bomb, Impact> collisions(Board board, List<Bomb> rolling, Set<Bomb> stopped) {
        BombRoll roll = new BombRoll(board, List.copyOf(rolling), stopped);
        roll.findBombsExplodingInPlace(roll.rolling);
        roll.findBombsEnteringATakenSquare(roll.rolling.stream()
                .filter(b -> !roll.impacts.containsKey(b)).collect(Collectors.toList()));
        return roll.impacts;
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
                boolean crossing = a != b && a.next().equals(b.getPosition()) && b.next().equals(a.getPosition());
                if (crossing && !impacts.containsKey(a) && !impacts.containsKey(b)) {
                    impacts.put(a, new Impact(a.getPosition(), Explosion.Cause.BOMB));
                    impacts.put(b, new Impact(b.getPosition(), Explosion.Cause.BOMB));
                }
            }
        }
    }

    /**
     * Rule 3: entering the square of a bomb that stays there (exploding in place or stopped by a
     * relay), or the same square as another bomb. A stopped bomb entered this way explodes too.
     *
     * @param bombs the bombs that are still rolling after rules 1 and 2
     */
    private void findBombsEnteringATakenSquare(List<Bomb> bombs) {
        Map<Point, Bomb> staying = new LinkedHashMap<>();
        impacts.forEach((bomb, impact) -> staying.put(impact.at(), bomb));
        stopped.forEach(bomb -> staying.put(bomb.getPosition(), bomb));
        Map<Point, Long> entering = bombs.stream()
                .collect(Collectors.groupingBy(Bomb::next, Collectors.counting()));
        for (Bomb bomb : bombs) {
            Point next = bomb.next();
            if (staying.containsKey(next) || entering.get(next) > 1) {
                impacts.put(bomb, new Impact(next, Explosion.Cause.BOMB));
                Bomb hit = staying.get(next);
                if (hit != null && stopped.contains(hit)) {
                    impacts.putIfAbsent(hit, new Impact(next, Explosion.Cause.BOMB));
                }
            }
        }
    }
}
