package com.codingame.game.model;

import com.codingame.game.action.ActionType;
import com.codingame.game.model.event.SwapEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Swap step of the turn, after the dashes: every attacker obeying {@code SWAP} with a swap cooldown
 * of 0 and not tackled this turn exchanges its square with a painter robot of its team. In
 * increasing robot id order, each one takes the closest painter robot of its team (Manhattan
 * distance, ties: lowest id) not swapped yet this turn. Every obeyed swap uses the cooldown, even
 * when there was no painter robot to swap with.
 */
final class SwapPhase {

    /** Every swap of the turn and the robots that used their swap. */
    record Outcome(List<SwapEvent> events, Set<Integer> swapperIds) {
    }

    private SwapPhase() {
    }

    /** @param tackledIds robots tackled this turn: they do not swap */
    static Outcome play(List<Robot> robots, Orders orders, Set<Integer> tackledIds) {
        List<SwapEvent> events = new ArrayList<>();
        Set<Integer> swapperIds = new HashSet<>();
        Set<Robot> swapped = new HashSet<>();
        for (Robot attacker : orders.robotsOrdering(ActionType.SWAP)) {
            if (attacker.getSwapCooldown() > 0 || tackledIds.contains(attacker.getId())) {
                continue;
            }
            swapperIds.add(attacker.getId());
            Optional<Robot> target = robots.stream()
                    .filter(r -> r.isPainter() && r.getTeam() == attacker.getTeam() && !swapped.contains(r))
                    .min(Comparator.comparingInt((Robot r) -> r.getPosition().manhattan(attacker.getPosition()))
                            .thenComparingInt(Robot::getId));
            if (target.isEmpty()) {
                continue;
            }
            Robot painter = target.get();
            swapped.add(painter);
            Point attackerFrom = attacker.getPosition();
            Point painterFrom = painter.getPosition();
            attacker.setPosition(painterFrom);
            painter.setPosition(attackerFrom);
            events.add(new SwapEvent(attacker.getId(), painter.getId(), attackerFrom, painterFrom));
        }
        return new Outcome(events, swapperIds);
    }
}
