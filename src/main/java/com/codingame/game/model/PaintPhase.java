package com.codingame.game.model;

import com.codingame.game.model.event.DashEvent;
import com.codingame.game.model.event.PaintEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Step 7 of the turn: every painter robot claims the square it stands on (after movement, portals,
 * dashes and swaps) and every square it slid through during its dash (not the wall it jumped over), unless it was stunned at the
 * start of the turn or knocked out during the turn (tackled by a dash or hit by an explosion).
 * Claims are applied with the bomb cones, all at once, by {@link PaintBatch} (step 8).
 */
final class PaintPhase {

    /** A square claimed by a painter robot. */
    record Claim(Robot robot, Point point) {

        int player() {
            return robot.getOwner();
        }

        PaintEvent toEvent(Set<Point> changed, Board board) {
            boolean painted = changed.contains(point) && board.get(point).isOwnedBy(player());
            return new PaintEvent(robot.getId(), player(), point, painted);
        }
    }

    private PaintPhase() {
    }

    /** @param knockedOutIds robots tackled or hit by an explosion this turn */
    static List<Claim> claims(List<Robot> robots, Orders orders, Set<Integer> knockedOutIds,
            List<DashEvent> dashes, Board board) {
        List<Claim> claims = new ArrayList<>();
        for (Robot robot : robots) {
            if (robot.isPainter() && !orders.isStunned(robot) && !knockedOutIds.contains(robot.getId())) {
                List<Point> trail = dashTrail(robot, dashes, board);
                for (Point p : trail) {
                    claims.add(new Claim(robot, p));
                }
                if (!trail.contains(robot.getPosition())) {
                    claims.add(new Claim(robot, robot.getPosition()));
                }
            }
        }
        return claims;
    }

    /**
     * The squares the painter's dash crossed, if it dashed, the arrival square included: the
     * arrival is painted even when an ally attacker swaps the painter away afterwards (the painter
     * then paints its new square too). The start square is not claimed (the painter ended the
     * previous turn there).
     */
    private static List<Point> dashTrail(Robot painter, List<DashEvent> dashes, Board board) {
        List<Point> trail = new ArrayList<>();
        for (DashEvent dash : dashes) {
            if (dash.getRobotId() == painter.getId()) {
                Point p = dash.getFrom();
                for (int i = 1; i <= dash.getLength(); i++) {
                    p = p.add(dash.getDirection());
                    if (board.isWalkable(p)) {
                        trail.add(p);
                    }
                }
            }
        }
        return trail;
    }
}
