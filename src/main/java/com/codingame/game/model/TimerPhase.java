package com.codingame.game.model;

import com.codingame.game.model.event.WakeUp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Steps 7 and 8 of the turn: cooldowns, stuns and wake-ups. */
final class TimerPhase {

    private TimerPhase() {
    }

    /**
     * Step 7. A robot that launched a bomb gets {@link Rules#BOMB_COOLDOWN}, the others lose 1
     * cooldown (relaying does not use the cooldown). A robot stunned at the start of the turn loses 1
     * stun. A robot hit this turn gets {@link Rules#STUN_DURATION}.
     *
     * <p>So after launching on turn t, the cooldown reads 5 on turn t+1 ... 1 on turn t+5 and 0 on
     * turn t+6; a robot hit on turn t ignores its commands on turns t+1 and t+2.
     */
    static void updateTimers(List<Robot> robots, Orders orders, BombPhase.Outcome bombs, int bombCooldown) {
        Set<Integer> launcherIds = bombs.launcherIds();
        Set<Integer> hitIds = bombs.hitRobotIds();
        for (Robot robot : robots) {
            if (launcherIds.contains(robot.getId())) {
                robot.setCooldown(bombCooldown);
            } else {
                robot.setCooldown(Math.max(0, robot.getCooldown() - 1));
            }
            if (orders.isStunned(robot)) {
                robot.setStun(robot.getStun() - 1);
            }
            if (hitIds.contains(robot.getId())) {
                robot.setStun(Rules.STUN_DURATION);
            }
        }
    }

    /**
     * Step 8, wake-up: a robot still stunned that is orthogonally adjacent to a robot of its team
     * that is not stunned loses 1 more stun. Every robot is checked with the values of step 7, all at
     * once (a robot woken up does not wake up another one this turn).
     */
    static List<WakeUp> wakeUp(List<Robot> robots) {
        Map<Robot, Robot> helpers = new LinkedHashMap<>();
        for (Robot robot : robots) {
            if (robot.isStunned()) {
                robots.stream()
                        .filter(other -> !other.isStunned() && other.getTeam() == robot.getTeam()
                                && other.getPosition().manhattan(robot.getPosition()) == 1)
                        .findFirst()
                        .ifPresent(helper -> helpers.put(robot, helper));
            }
        }
        List<WakeUp> wakeUps = new ArrayList<>();
        helpers.forEach((robot, helper) -> {
            robot.setStun(robot.getStun() - 1);
            wakeUps.add(new WakeUp(robot.getId(), helper.getId(), robot.getStun()));
        });
        return wakeUps;
    }
}
