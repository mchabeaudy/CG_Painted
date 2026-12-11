package com.codingame.game.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Finds the areas a player captures, and the order in which their squares flip. */
final class AreaFinder {

    private final Board board;

    AreaFinder(Board board) {
        this.board = board;
    }

    /**
     * Connected areas (4-neighbourhood) of non-wall squares not painted by the player that contain
     * none of the given opponent robot squares.
     */
    List<List<Point>> capturableAreas(int player, Collection<Point> opponentRobots) {
        Set<Point> visited = new HashSet<>();
        List<List<Point>> areas = new ArrayList<>();
        for (Point start : board.points()) {
            if (!isOpen(start, player) || visited.contains(start)) {
                continue;
            }
            List<Point> area = flood(start, player, visited);
            if (area.stream().noneMatch(opponentRobots::contains)) {
                areas.add(area);
            }
        }
        return areas;
    }

    /**
     * Squares of an area grouped by distance (inside the area) from the squares touching the
     * player's paint. If no square touches the paint, the whole area is a single wave.
     */
    List<List<Point>> waves(int player, List<Point> area) {
        Set<Point> inArea = new HashSet<>(area);
        Map<Point, Integer> distances = new HashMap<>();
        Deque<Point> queue = new ArrayDeque<>();
        for (Point p : area) {
            if (board.walkableNeighbours(p).stream().anyMatch(n -> board.get(n).isOwnedBy(player))) {
                distances.put(p, 0);
                queue.add(p);
            }
        }
        if (queue.isEmpty()) {
            return List.of(area);
        }
        List<List<Point>> waves = new ArrayList<>();
        while (!queue.isEmpty()) {
            Point p = queue.poll();
            int distance = distances.get(p);
            if (waves.size() == distance) {
                waves.add(new ArrayList<>());
            }
            waves.get(distance).add(p);
            for (Point n : board.walkableNeighbours(p)) {
                if (inArea.contains(n) && !distances.containsKey(n)) {
                    distances.put(n, distance + 1);
                    queue.add(n);
                }
            }
        }
        return waves;
    }

    private boolean isOpen(Point p, int player) {
        return board.get(p).isPaintable() && !board.get(p).isOwnedBy(player);
    }

    private List<Point> flood(Point start, int player, Set<Point> visited) {
        List<Point> area = new ArrayList<>();
        Deque<Point> queue = new ArrayDeque<>();
        visited.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            Point p = queue.poll();
            area.add(p);
            for (Point n : board.walkableNeighbours(p)) {
                if (isOpen(n, player) && visited.add(n)) {
                    queue.add(n);
                }
            }
        }
        return area;
    }
}
