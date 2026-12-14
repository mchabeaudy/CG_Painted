package com.codingame.game.model;

import java.util.List;
import java.util.Set;

/** Step 9, the last step of the turn: cooldowns and stuns. */
final class TimerPhase {

    /** Robots that used a cooldown action or were knocked out this turn. */
    record Usage(Set<Integer> launcherIds, Set<Integer> dasherIds, Set<Integer> swapperIds,
            Set<Integer> bombHitIds, Set<Integer> tackledIds) {
    }

    private TimerPhase() {
    }

    /**
     * A robot that launched a bomb, dashed or swapped gets the cooldown of that action
     * ({@link Rules#BOMB_COOLDOWN}, {@link Rules#DASH_COOLDOWN}, {@link Rules#SWAP_COOLDOWN}); its
     * other cooldowns lose 1. A robot stunned at the start of the turn loses 1 stun. Then a robot
     * hit by an explosion gets {@link Rules#STUN_DURATION}, and a robot tackled gets at least
     * {@link Rules#TACKLE_STUN}.
     *
     * <p>So a cooldown c set on turn t reads c on turn t+1 and 0 on turn t+c+1 (ready again); a robot
     * hit by a bomb on turn t ignores its commands on turns t+1 to t+3, a tackled robot on turn t+1.
     */
    static void updateTimers(List<Robot> robots, Orders orders, Usage usage) {
        for (Robot robot : robots) {
            int id = robot.getId();
            robot.setBombCooldown(next(robot.getBombCooldown(), usage.launcherIds().contains(id), Rules.BOMB_COOLDOWN));
            robot.setDashCooldown(next(robot.getDashCooldown(), usage.dasherIds().contains(id), Rules.dashCooldown(robot.getRole())));
            robot.setSwapCooldown(next(robot.getSwapCooldown(), usage.swapperIds().contains(id), Rules.SWAP_COOLDOWN));
            if (orders.isStunned(robot)) {
                robot.setStun(robot.getStun() - 1);
            }
            if (usage.bombHitIds().contains(id)) {
                robot.setStun(Rules.STUN_DURATION);
            }
            if (usage.tackledIds().contains(id)) {
                robot.setStun(Math.max(robot.getStun(), Rules.TACKLE_STUN));
            }
        }
    }

    private static int next(int cooldown, boolean used, int fullCooldown) {
        return used ? fullCooldown : Math.max(0, cooldown - 1);
    }
}
