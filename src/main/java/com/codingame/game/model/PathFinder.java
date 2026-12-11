package com.codingame.game.model;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Shortest paths for {@code MOVE x y}: walls are obstacles, robots are ignored, and stepping on a
 * portal lands on the linked portal.
 */
final class PathFinder {

    /** Neighbour exploration order, which breaks ties between shortest paths. */
    private static final Direction[] ORDER = {Direction.LEFT, Direction.RIGHT, Direction.UP, Direction.DOWN};

    private final Board board;
    private final Map<Point, Point> portalExits = new HashMap<>();

    PathFinder(Board board, List<Portal> portals) {
        this.board = board;
        portals.forEach(portal -> portalExits.put(portal.getPosition(), portal.getExit()));
    }

    /**
     * Direction of the first step of a shortest path, or null when the target is the start, a wall,
     * outside the board or unreachable.
     */
    Direction firstStep(Point start, Point target) {
        if (start.equals(target) || !board.isWalkable(target)) {
            return null;
        }
        Map<Point, Direction> firstSteps = new HashMap<>();
        firstSteps.put(start, null);
        Deque<Point> queue = new ArrayDeque<>();
        queue.add(start);
        while (!queue.isEmpty()) {
            Point current = queue.poll();
            Direction first = firstSteps.get(current);
            for (Direction d : ORDER) {
                Point step = current.add(d);
                if (!board.isWalkable(step)) {
                    continue;
                }
                Direction stepFirst = first == null ? d : first;
                Point landing = portalExits.getOrDefault(step, step);
                if (step.equals(target) || landing.equals(target)) {
                    return stepFirst;
                }
                if (!firstSteps.containsKey(landing)) {
                    firstSteps.put(landing, stepFirst);
                    queue.add(landing);
                }
            }
        }
        return null;
    }
}
