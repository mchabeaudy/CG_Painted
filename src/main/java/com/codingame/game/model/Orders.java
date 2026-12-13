package com.codingame.game.model;

import com.codingame.game.action.ActionType;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Step 1 of the turn: the commands that are obeyed. A robot stunned at the start of the turn
 * ignores its command for the whole turn (even if its stun ends during the turn). A command its
 * role may not give (the parser already refuses it) is ignored as well.
 */
final class Orders {

    private final List<Robot> stunned;
    private final Set<Robot> stunnedSet;
    private final List<Robot> obeying;
    private final Set<Robot> obeyingSet;

    private Orders(List<Robot> robots) {
        this.stunned = robots.stream().filter(Robot::isStunned).collect(Collectors.toList());
        this.obeying = robots.stream().filter(r -> !r.isStunned()).collect(Collectors.toList());
        this.stunnedSet = new HashSet<>(stunned);
        this.obeyingSet = new HashSet<>(obeying);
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
        return stunnedSet.contains(robot);
    }

    /** Robots that obey a command of this type, by increasing id. */
    List<Robot> robotsOrdering(ActionType type) {
        return obeying.stream().filter(r -> gives(r, type)).collect(Collectors.toList());
    }

    /** True when the robot obeys a command of this type. */
    boolean obeys(Robot robot, ActionType type) {
        return gives(robot, type) && obeyingSet.contains(robot);
    }

    private static boolean gives(Robot robot, ActionType type) {
        return robot.getAction().getType() == type && type.isAllowedFor(robot.getRole());
    }
}
