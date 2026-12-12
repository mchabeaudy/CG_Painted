package com.codingame.game.model;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Shortest paths for {@code MOVE x y}: walls are obstacles, robots are ignored, and stepping on a
 * portal lands on the linked portal.
 *
 * <p>Ties between shortest paths are broken by the neighbour exploration order: LEFT, RIGHT, UP,
 * DOWN for team 0, and its mirror image by the map symmetry for team 1 (RIGHT, LEFT, UP, DOWN on a
 * left/right mirrored map, RIGHT, LEFT, DOWN, UP on a half-turn map). The map is symmetric, so a
 * robot of team 1 takes exactly the mirror image of the path a robot of team 0 takes toward the
 * mirrored target: an absolute order would favour one side.
 */
final class PathFinder {

    /** Neighbour exploration order of team 0. */
    private static final Direction[] TEAM0_ORDER = {Direction.LEFT, Direction.RIGHT, Direction.UP, Direction.DOWN};

    private final Board board;
    private final Map<Point, Point> portalExits = new HashMap<>();
    /** Exploration order of each team. */
    private final Direction[][] orders;

    /** @param halfTurn true when the map is symmetric by a half turn, false for a left/right mirror */
    PathFinder(Board board, List<Portal> portals, boolean halfTurn) {
        this.board = board;
        portals.forEach(portal -> portalExits.put(portal.getPosition(), portal.getExit()));
        Direction[] team1Order = new Direction[TEAM0_ORDER.length];
        for (int i = 0; i < TEAM0_ORDER.length; i++) {
            Direction d = TEAM0_ORDER[i];
            team1Order[i] = d.getDx() != 0 || halfTurn ? d.opposite() : d;
        }
        this.orders = new Direction[][] {TEAM0_ORDER, team1Order};
    }

    /**
     * Direction of the first step of a shortest path for a robot of the team, or null when the
     * target is the start, a wall, outside the board or unreachable.
     */
    Direction firstStep(int team, Point start, Point target) {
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
            for (Direction d : orders[team]) {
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
