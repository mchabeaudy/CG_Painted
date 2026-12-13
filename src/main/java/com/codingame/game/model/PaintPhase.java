package com.codingame.game.model;

import com.codingame.game.model.event.DashEvent;
import com.codingame.game.model.event.PaintEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Paint step of the turn: every painter robot claims the square it stands on (after movement,
 * portals, dashes and swaps), unless it was stunned at the start of the turn or knocked out during
 * the turn (tackled by a dash or hit by an explosion). Claims are applied with the bomb cones, all
 * at once, by {@link PaintBatch}.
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
            List<DashEvent> dashes) {
        List<Claim> claims = new ArrayList<>();
        for (Robot robot : robots) {
            if (robot.isPainter() && !orders.isStunned(robot) && !knockedOutIds.contains(robot.getId())) {
                for (DashEvent dash : dashes) {
                    // the squares a painter slid through (the start square is already its own)
                    if (dash.getRobotId() == robot.getId()) {
                        Point p = dash.getFrom();
                        for (int i = 1; i < dash.getLength(); i++) {
                            p = p.add(dash.getDirection());
                            claims.add(new Claim(robot, p));
                        }
                    }
                }
                claims.add(new Claim(robot, robot.getPosition()));
            }
        }
        return claims;
    }
}
