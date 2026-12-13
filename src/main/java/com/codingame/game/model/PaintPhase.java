package com.codingame.game.model;

import com.codingame.game.action.ActionType;
import com.codingame.game.model.event.PaintEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Step 4 of the turn: squares claimed by PAINT commands. Claims are only applied with the bomb
 * cones, all at once, by {@link PaintBatch}.
 *
 * <p>PAINT claims the robot's own square. <b>Duo paint:</b> two orthogonally adjacent robots of
 * allied players (same team, different players: not two robots of the same player) that both
 * PAINT also claim the square on their far side, extending the pair into a line of 4: for A at p
 * and B at p+d, A claims p-d and B claims p+2d (walls and squares outside the board are skipped).
 * A robot with several partners applies each pair.
 */
final class PaintPhase {

    /** A square claimed by a robot; {@code partner} is set for a duo paint bonus square. */
    record Claim(Robot robot, Point point, Robot partner) {

        int player() {
            return robot.getOwner();
        }

        PaintEvent toEvent(Set<Point> changed, Board board) {
            boolean painted = changed.contains(point) && board.get(point).isOwnedBy(player());
            int partnerId = partner == null ? PaintEvent.NO_PARTNER : partner.getId();
            return new PaintEvent(robot.getId(), player(), point, partnerId, painted);
        }
    }

    private final Board board;

    PaintPhase(Board board) {
        this.board = board;
    }

    List<Claim> claims(Orders orders) {
        return claims(orders, List.of(), RuleOptions.Roles.OFF, Set.of());
    }

    /** Roles variant: painters also claim their square at the end of every turn (not when stunned in P-a). */
    List<Claim> claims(Orders orders, List<Robot> all, RuleOptions.Roles roles, Set<Integer> tackled) {
        List<Robot> painters = orders.robotsOrdering(ActionType.PAINT);
        List<Claim> claims = new ArrayList<>();
        painters.forEach(r -> claims.add(new Claim(r, r.getPosition(), null)));
        if (roles.enabled) {
            for (Robot r : all) {
                if (roles.isPainter(r.getOwner()) && (roles.stunnedPaints || !orders.isStunned(r))
                        && !(roles.tackleCancels && tackled.contains(r.getId()))) {
                    claims.add(new Claim(r, r.getPosition(), null));
                }
            }
        }
        for (int i = 0; i < painters.size(); i++) {
            for (int j = i + 1; j < painters.size(); j++) {
                addDuoClaims(painters.get(i), painters.get(j), claims);
            }
        }
        return claims;
    }

    private void addDuoClaims(Robot a, Robot b, List<Claim> claims) {
        Direction aToB = Direction.between(a.getPosition(), b.getPosition());
        if (aToB == null || !areAllies(a, b)) {
            return;
        }
        Point behindA = a.getPosition().add(aToB.opposite());
        Point behindB = b.getPosition().add(aToB);
        if (board.isWalkable(behindA)) {
            claims.add(new Claim(a, behindA, b));
        }
        if (board.isWalkable(behindB)) {
            claims.add(new Claim(b, behindB, a));
        }
    }

    /** Robots of two different players of the same team. */
    private static boolean areAllies(Robot a, Robot b) {
        return a.getOwner() != b.getOwner() && a.getTeam() == b.getTeam();
    }
}
