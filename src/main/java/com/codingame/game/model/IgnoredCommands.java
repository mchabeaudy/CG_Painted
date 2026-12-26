package com.codingame.game.model;

import com.codingame.game.action.Action;
import com.codingame.game.action.ActionType;
import com.codingame.game.model.event.DashEvent;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

/**
 * The valid commands of a turn that did nothing, with the reason, for the console of the players: stunned robot,
 * action on cooldown, MOVE to a square where the robot can never go, SWAP with an id that is not an ally painter,
 * SWAP or BOMB of a robot knocked out first, DASH that could not start. A step blocked by another robot is not
 * listed: the viewer shows it.
 *
 * <p>Usage: create it before the turn is played (the turn changes positions, stuns and cooldowns), then ask for the
 * {@link #lines} with the result of the turn.
 */
public final class IgnoredCommands {

    /** Reason of each ignored command, null for the commands that the turn may obey, by increasing robot id. */
    private final Map<Robot, String> reasons = new LinkedHashMap<>();

    public IgnoredCommands(GameState state) {
        for (Robot robot : state.getRobots()) {
            if (robot.getAction().getType() != ActionType.WAIT) {
                reasons.put(robot, reasonBefore(state, robot));
            }
        }
    }

    /** One line per ignored command. */
    public List<String> lines(TurnResult result, IntFunction<String> nickname) {
        reasons.replaceAll((robot, reason) -> reason != null ? reason : reasonAfter(result, robot));
        return reasons.entrySet().stream().filter(e -> e.getValue() != null)
                .map(e -> String.format("%s's robot %d: %s ignored (%s)", nickname.apply(e.getKey().getOwner()),
                        e.getKey().getId(), e.getKey().getAction().instruction(), e.getValue()))
                .collect(Collectors.toList());
    }

    private static String reasonBefore(GameState state, Robot robot) {
        Action action = robot.getAction();
        int cooldown = robot.getCooldown(action.getType());
        if (robot.isStunned()) {
            return "stunned";
        }
        if (cooldown > 0) {
            return "cooldown " + cooldown;
        }
        switch (action.getType()) {
            case MOVE:
                return moveReason(state, robot);
            case SWAP:
                Robot target = state.getRobots().stream().filter(r -> r.getId() == action.getRobotId())
                        .findFirst().orElse(null);
                return target != null && target.isPainter() && target.getTeam() == robot.getTeam() ? null
                        : "not the id of an ally painter, cooldown used";
            default:
                return null;
        }
    }

    private static String moveReason(GameState state, Robot robot) {
        Action action = robot.getAction();
        Board board = state.getBoard();
        Point target = action.getDirection() == null ? action.getTarget()
                : robot.getPosition().add(action.getDirection());
        if (!board.inBounds(target)) {
            return "outside the map";
        }
        if (board.get(target) == Cell.WALL) {
            return "wall";
        }
        if (target.equals(robot.getPosition())) {
            return "already there";
        }
        return action.getDirection() != null || state.hasPath(robot, target) ? null : "unreachable";
    }

    /** What stopped a command that was neither stunned, on cooldown nor aimed at an impossible target. */
    private static String reasonAfter(TurnResult result, Robot robot) {
        int id = robot.getId();
        switch (robot.getAction().getType()) {
            case SWAP:
                return result.getSwaps().stream().anyMatch(s -> s.getAttackerRobotId() == id) ? null : "knocked out";
            case BOMB:
                return result.getLaunches().stream().anyMatch(b -> b.getRobotId() == id) ? null : "knocked out";
            case DASH:
                boolean stuck = result.getDashes().stream()
                        .anyMatch((DashEvent d) -> d.getRobotId() == id && d.getLength() == 0 && !d.isTackle());
                return !stuck ? null
                        : result.getTackledRobotIds().contains(id) ? "tackled, cooldown used" : "blocked, cooldown used";
            default:
                return null;
        }
    }
}
