package com.codingame.game.model;

import com.codingame.game.action.ActionType;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Step 1 of the turn: the commands that are obeyed. A robot stunned at the start of the turn
 * ignores its command for the whole turn (even if its stun ends during the turn); being hit during
 * the turn does not cancel a command (the stun only starts next turn).
 */
final class Orders {

    private final List<Robot> stunned;
    private final List<Robot> obeying;

    private Orders(List<Robot> robots) {
        this.stunned = robots.stream().filter(Robot::isStunned).collect(Collectors.toList());
        this.obeying = robots.stream().filter(r -> !r.isStunned()).collect(Collectors.toList());
    }

    /** @param robots the robots on the board, by increasing id */
    static Orders of(List<Robot> robots) {
        return new Orders(robots);
    }

    /** Robots that ignore their command this turn, by increasing id. */
    List<Robot> stunned() {
        return stunned;
    }

    boolean isStunned(Robot robot) {
        return stunned.contains(robot);
    }

    /** Robots that obey a command of this type, by increasing id. */
    List<Robot> robotsOrdering(ActionType type) {
        return obeying.stream().filter(r -> r.getAction().getType() == type).collect(Collectors.toList());
    }

    /** True when the robot obeys a command of this type. */
    boolean obeys(Robot robot, ActionType type) {
        return robot.getAction().getType() == type && obeying.contains(robot);
    }
}
