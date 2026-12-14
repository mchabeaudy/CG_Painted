package com.codingame.game.model;

import com.codingame.game.action.ActionType;
import com.codingame.game.model.event.DashEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Step 4 of the turn, after movement and portals: every robot obeying {@code DASH dir} with a
 * dash cooldown of 0 slides up to {@link Rules#DASH_RANGE} squares ({@link Rules#PAINTER_DASH_RANGE} for a
 * painter, whose dash never tackles: an enemy there is only an obstacle) in that direction, one square
 * per sub-step, all dashers at the same time. In each sub-step, with the positions of the robots at
 * its start:
 *
 * <ul>
 * <li>a dasher whose next square is a wall or outside the board stops;</li>
 * <li>a dasher whose next square holds a robot stops; an enemy robot there is <b>tackled</b>;</li>
 * <li>several dashers entering the same square all stop;</li>
 * <li>the others move one square.</li>
 * </ul>
 *
 * A dash ignores portals and bombs. Every obeyed dash uses the cooldown, even when the robot could
 * not move.
 */
final class DashPhase {

    /** Every dash of the turn, the robots that dashed and the robots tackled. */
    record Outcome(List<DashEvent> events, Set<Integer> dasherIds, Set<Integer> tackledIds) {
    }

    private final Board board;

    DashPhase(Board board) {
        this.board = board;
    }

    Outcome play(List<Robot> robots, Orders orders) {
        Map<Robot, Point> starts = new LinkedHashMap<>();
        Map<Robot, Integer> victimIds = new HashMap<>();
        for (Robot robot : orders.robotsOrdering(ActionType.DASH)) {
            if (robot.getDashCooldown() == 0) {
                starts.put(robot, robot.getPosition());
                robot.setFacing(robot.getAction().getDirection());
            }
        }
        List<Robot> sliding = new ArrayList<>(starts.keySet());
        for (int squaresDone = 0; squaresDone < Rules.DASH_RANGE && !sliding.isEmpty(); squaresDone++) {
            sliding = slideOneSquare(withRangeLeft(sliding, squaresDone), robots, victimIds);
        }
        List<DashEvent> events = new ArrayList<>();
        Set<Integer> dasherIds = new LinkedHashSet<>();
        Set<Integer> tackledIds = new LinkedHashSet<>();
        starts.forEach((robot, from) -> {
            int victim = victimIds.getOrDefault(robot, DashEvent.NO_ROBOT);
            events.add(new DashEvent(robot.getId(), from, robot.getPosition(), robot.getAction().getDirection(),
                    victim));
            dasherIds.add(robot.getId());
            if (victim != DashEvent.NO_ROBOT) {
                tackledIds.add(victim);
            }
        });
        return new Outcome(events, dasherIds, tackledIds);
    }

    /** The dashers whose range (it depends on the role) is longer than the squares already covered. */
    private static List<Robot> withRangeLeft(List<Robot> dashers, int squaresDone) {
        return dashers.stream().filter(r -> squaresDone < Rules.dashRange(r.getRole())).collect(Collectors.toList());
    }

    /**
     * One sub-step.
     *
     * @param victimIds filled with the robot each dasher tackles
     * @return the dashers that moved and keep sliding
     */
    private List<Robot> slideOneSquare(List<Robot> sliding, List<Robot> robots, Map<Robot, Integer> victimIds) {
        Map<Point, Robot> occupants = new HashMap<>();
        robots.forEach(r -> occupants.put(r.getPosition(), r));
        Map<Robot, Point> wanted = new LinkedHashMap<>();
        for (Robot robot : sliding) {
            Point next = robot.getPosition().add(robot.getAction().getDirection());
            Robot there = occupants.get(next);
            if (there != null) {
                if (there.getTeam() != robot.getTeam() && !robot.isPainter()) {
                    victimIds.put(robot, there.getId());
                }
            } else if (board.isWalkable(next)) {
                wanted.put(robot, next);
            }
        }
        Map<Point, Integer> demand = new HashMap<>();
        wanted.values().forEach(p -> demand.merge(p, 1, Integer::sum));
        List<Robot> moved = new ArrayList<>();
        wanted.forEach((robot, next) -> {
            if (demand.get(next) == 1) {
                robot.setPosition(next);
                moved.add(robot);
            }
        });
        return moved;
    }
}
