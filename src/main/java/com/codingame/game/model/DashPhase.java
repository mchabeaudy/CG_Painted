package com.codingame.game.model;

import com.codingame.game.action.ActionType;
import com.codingame.game.model.event.DashEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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
 * <li>a dasher whose next square is a wall or outside the board stops; a <b>painter</b> that has not moved yet
 * jumps over a wall instead: the square just behind the wall is then its next square (if that one is a wall too,
 * or outside the board, it stops), and the jump uses its two squares of range;</li>
 * <li>a dasher whose next square holds a robot stops, and an enemy robot there is <b>tackled</b> by an
 * attacker, except when that robot is itself dashing in the <b>same direction</b> during this sub-step
 * (dash in file): the dasher then follows it into its square if it leaves it, and otherwise stops
 * (tackling it if it is an enemy and the dasher an attacker);</li>
 * <li>several dashers trying to enter the same empty square all stop, and nobody is tackled;</li>
 * <li>a robot tackled during a sub-step does not move in it and its dash ends (knocked out); its own
 * tackles of that same sub-step still count (two dashers can tackle each other);</li>
 * <li>the others move one square.</li>
 * </ul>
 *
 * A dasher that stops never slides again this turn. Who leaves its square is resolved from the front of
 * each file of same-direction dashers to its back, so a whole file advances together, and stops behind its
 * first robot when that one is blocked, contested or tackled. A dash ignores portals and bombs. Every
 * obeyed dash uses the cooldown, even when the robot could not move.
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
        for (int subStep = 1; subStep <= Rules.DASH_RANGE && !sliding.isEmpty(); subStep++) {
            sliding = slideOneSquare(withRangeLeft(sliding, starts), starts, robots, victimIds);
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

    /** The dashers whose range (it depends on the role) is longer than the distance already covered. */
    private static List<Robot> withRangeLeft(List<Robot> dashers, Map<Robot, Point> starts) {
        return dashers.stream()
                .filter(r -> starts.get(r).manhattan(r.getPosition()) < Rules.dashRange(r.getRole()))
                .collect(Collectors.toList());
    }

    /** The square the dasher enters next if it can: the adjacent one, or the one behind a wall that a painter jumps over. */
    private Point nextSquare(Robot robot, Point start) {
        Direction direction = robot.getAction().getDirection();
        Point next = robot.getPosition().add(direction);
        boolean jumps = robot.isPainter() && robot.getPosition().equals(start)
                && board.inBounds(next) && board.get(next) == Cell.WALL;
        return jumps ? next.add(direction) : next;
    }

    /**
     * One sub-step.
     *
     * @param victimIds filled with the robot each dasher tackles
     * @return the dashers that moved and keep sliding
     */
    private List<Robot> slideOneSquare(List<Robot> sliding, Map<Robot, Point> starts, List<Robot> robots,
            Map<Robot, Integer> victimIds) {
        Map<Point, Robot> occupants = new HashMap<>();
        robots.forEach(r -> occupants.put(r.getPosition(), r));
        Set<Robot> slidingSet = new HashSet<>(sliding);
        Map<Robot, Point> nextSquares = new HashMap<>();
        Map<Robot, Point> wanted = new LinkedHashMap<>();
        Map<Robot, Robot> leaders = new LinkedHashMap<>();
        Set<Robot> tackledNow = new HashSet<>();
        for (Robot robot : sliding) {
            Point next = nextSquare(robot, starts.get(robot));
            nextSquares.put(robot, next);
            Robot there = occupants.get(next);
            if (there != null) {
                if (slidingSet.contains(there)
                        && there.getAction().getDirection() == robot.getAction().getDirection()) {
                    leaders.put(robot, there);
                } else if (tackles(robot, there)) {
                    victimIds.put(robot, there.getId());
                    tackledNow.add(there);
                }
            } else if (board.isWalkable(next)) {
                wanted.put(robot, next);
            }
        }
        Map<Point, Integer> demand = new HashMap<>();
        wanted.values().forEach(p -> demand.merge(p, 1, Integer::sum));
        Map<Robot, Boolean> leaves = new HashMap<>();
        for (Robot robot : sliding) {
            leaves(robot, wanted, leaders, demand, tackledNow, leaves);
        }
        // a follower whose leader stays stops behind it, and tackles it if it may (the leader stays anyway)
        leaders.forEach((robot, leader) -> {
            if (!leaves.get(leader) && tackles(robot, leader)) {
                victimIds.put(robot, leader.getId());
            }
        });
        List<Robot> moved = new ArrayList<>();
        for (Robot robot : sliding) {
            if (leaves.get(robot)) {
                robot.setPosition(nextSquares.get(robot));
                moved.add(robot);
            }
        }
        return moved;
    }

    /** True when the dasher tackles the robot it stops against: an enemy, and the dasher is an attacker. */
    private static boolean tackles(Robot dasher, Robot there) {
        return there.getTeam() != dasher.getTeam() && !dasher.isPainter();
    }

    /**
     * Whether the dasher moves one square in this sub-step: it is not tackled, and its next square is
     * empty and wanted by no other dasher, or is left by the same-direction dasher standing on it.
     * Memoized in {@code leaves}; files are straight lines, so the recursion always ends.
     */
    private static boolean leaves(Robot robot, Map<Robot, Point> wanted, Map<Robot, Robot> leaders,
            Map<Point, Integer> demand, Set<Robot> tackledNow, Map<Robot, Boolean> leaves) {
        Boolean known = leaves.get(robot);
        if (known != null) {
            return known;
        }
        boolean result;
        if (tackledNow.contains(robot)) {
            result = false;
        } else if (wanted.containsKey(robot)) {
            result = demand.get(wanted.get(robot)) == 1;
        } else if (leaders.containsKey(robot)) {
            result = leaves(leaders.get(robot), wanted, leaders, demand, tackledNow, leaves);
        } else {
            result = false;
        }
        leaves.put(robot, result);
        return result;
    }
}
