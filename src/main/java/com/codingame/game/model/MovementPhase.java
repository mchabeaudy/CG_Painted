package com.codingame.game.model;

import com.codingame.game.action.Action;
import com.codingame.game.action.ActionType;
import com.codingame.game.model.event.MoveEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Step 2 of the turn: simultaneous movement.
 *
 * <ul>
 * <li>The destination must be inside the board and not a wall, otherwise the robot stays.</li>
 * <li>Several robots wanting the same square: none of them moves.</li>
 * <li>Two robots cannot swap squares.</li>
 * <li>A robot cannot enter a square whose robot stays. Repeated until stable, so a blocked robot
 * becomes an obstacle for the others while trains of robots (A follows B) still move.</li>
 * </ul>
 *
 * Moving does not paint and rolling bombs are not obstacles for robots.
 */
final class MovementPhase {

    /** Every attempted step, and the robots that actually walked to another square. */
    record Outcome(List<MoveEvent> events, Set<Robot> walked) {
    }

    private final Board board;
    private final PathFinder pathFinder;

    MovementPhase(Board board, PathFinder pathFinder) {
        this.board = board;
        this.pathFinder = pathFinder;
    }

    /** Moves the robots that obey a MOVE command. */
    Outcome play(List<Robot> robots, Orders orders) {
        Map<Robot, Direction> steps = new LinkedHashMap<>();
        Map<Robot, Point> wanted = new LinkedHashMap<>();
        for (Robot robot : orders.robotsOrdering(ActionType.MOVE)) {
            Direction step = requestedStep(robot);
            if (step == null) {
                continue;
            }
            robot.setFacing(step);
            steps.put(robot, step);
            Point destination = robot.getPosition().add(step);
            if (board.isWalkable(destination)) {
                wanted.put(robot, destination);
            }
        }
        Map<Robot, Point> movers = resolveConflicts(wanted, robots);
        List<MoveEvent> events = new ArrayList<>();
        steps.forEach((robot, step) ->
                events.add(new MoveEvent(robot.getId(), robot.getPosition(), step, !movers.containsKey(robot))));
        movers.forEach(Robot::setPosition);
        return new Outcome(events, movers.keySet());
    }

    /**
     * Direction of the step a MOVE command asks for: its direction, or the first step of a shortest
     * path for {@code MOVE x y} (null when there is no path or the robot is already there).
     */
    private Direction requestedStep(Robot robot) {
        Action action = robot.getAction();
        if (action.getDirection() != null) {
            return action.getDirection();
        }
        return pathFinder.firstStep(robot.getTeam(), robot.getPosition(), action.getTarget());
    }

    /**
     * @param wanted destination of each robot trying to move (an adjacent walkable square)
     * @param robots every robot of the board
     * @return the destination of the robots that actually move
     */
    private static Map<Robot, Point> resolveConflicts(Map<Robot, Point> wanted, List<Robot> robots) {
        Map<Robot, Point> moving = new LinkedHashMap<>(wanted);
        Map<Point, Robot> occupants = new HashMap<>();
        robots.forEach(r -> occupants.put(r.getPosition(), r));
        boolean changed = true;
        while (changed) {
            Map<Point, Integer> demand = new HashMap<>();
            moving.values().forEach(p -> demand.merge(p, 1, Integer::sum));
            Set<Robot> failed = new HashSet<>();
            moving.forEach((robot, destination) -> {
                Robot occupant = occupants.get(destination);
                boolean contested = demand.get(destination) > 1;
                boolean occupantStays = occupant != null && !moving.containsKey(occupant);
                boolean swap = occupant != null && robot.getPosition().equals(moving.get(occupant));
                if (contested || occupantStays || swap) {
                    failed.add(robot);
                }
            });
            failed.forEach(moving::remove);
            changed = !failed.isEmpty();
        }
        return moving;
    }
}
