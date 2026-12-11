package com.codingame.game.model;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Simultaneous movement: several robots wanting the same square do not move, swaps are
 * forbidden and a robot cannot enter a square whose robot stays. Repeated until stable, so a
 * blocked robot becomes an obstacle for the others while trains of robots still move.
 */
final class MovementResolver {

    private MovementResolver() {
    }

    /**
     * @param wanted destination of each robot trying to move (an adjacent walkable square)
     * @param robots every robot of the board
     * @return the destination of the robots that actually move
     */
    static Map<Robot, Point> resolve(Map<Robot, Point> wanted, List<Robot> robots) {
        Map<Robot, Point> moving = new LinkedHashMap<>(wanted);
        Map<Point, Robot> occupants = new HashMap<>();
        robots.forEach(r -> occupants.put(r.getPosition(), r));
        boolean changed = true;
        while (changed) {
            Set<Robot> failed = new HashSet<>();
            Map<Point, Integer> demand = new HashMap<>();
            moving.values().forEach(p -> demand.merge(p, 1, Integer::sum));
            for (Map.Entry<Robot, Point> move : moving.entrySet()) {
                Robot robot = move.getKey();
                Point destination = move.getValue();
                Robot occupant = occupants.get(destination);
                boolean occupantStays = occupant != null && !moving.containsKey(occupant);
                boolean swap = occupant != null && robot.getPosition().equals(moving.get(occupant));
                if (demand.get(destination) > 1 || occupantStays || swap) {
                    failed.add(robot);
                }
            }
            failed.forEach(moving::remove);
            changed = !failed.isEmpty();
        }
        return moving;
    }
}
