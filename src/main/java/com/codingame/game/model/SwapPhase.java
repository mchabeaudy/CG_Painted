package com.codingame.game.model;

import com.codingame.game.action.ActionType;
import com.codingame.game.model.event.SwapEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Step 5 of the turn, after the dashes: every attacker obeying {@code SWAP robotId} with a swap cooldown
 * of 0 and not tackled this turn exchanges its square with the painter robot of its team it named. Swaps
 * are resolved one after the other, in increasing attacker id order: when two attackers name the same
 * painter, it is moved twice. Every obeyed swap uses the cooldown, even when the id is not the one of a
 * painter robot of the team on the board (nothing moves then).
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
        for (Robot attacker : orders.robotsOrdering(ActionType.SWAP)) {
            if (attacker.getSwapCooldown() > 0 || tackledIds.contains(attacker.getId())) {
                continue;
            }
            swapperIds.add(attacker.getId());
            Optional<Robot> target = robots.stream()
                    .filter(r -> r.getId() == attacker.getAction().getRobotId()
                            && r.isPainter() && r.getTeam() == attacker.getTeam())
                    .findFirst();
            if (target.isEmpty()) {
                continue;
            }
            Robot painter = target.get();
            Point attackerFrom = attacker.getPosition();
            Point painterFrom = painter.getPosition();
            attacker.setPosition(painterFrom);
            painter.setPosition(attackerFrom);
            events.add(new SwapEvent(attacker.getId(), painter.getId(), attackerFrom, painterFrom));
        }
        return new Outcome(events, swapperIds);
    }
}
