package com.codingame.game.model;

import com.codingame.game.action.ActionType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Roles variant (lab only, {@link RuleOptions.Roles}): the attacker kit and the command filter. After movement and
 * portals: DASH (up to dashRange squares in a line, an enemy robot bumped into is stunned), SWAP (exchange with the
 * closest painter of the team), BARRIER (temporary wall on the adjacent square). Barriers are walls of the board
 * while they last (the previous cell is restored when they expire).
 */
final class RolePhase {

    private static final class Barrier {
        final Point point;
        final Cell under;
        final int owner;
        int turns;
        boolean fresh = true;

        Barrier(Point point, Cell under, int owner, int turns) {
            this.point = point;
            this.under = under;
            this.owner = owner;
            this.turns = turns;
        }
    }

    private final Board board;
    private final RuleOptions.Roles roles;
    private final List<Portal> portals;
    private final List<Barrier> barriers = new ArrayList<>();
    RoleReport report = new RoleReport();

    RolePhase(Board board, RuleOptions.Roles roles, List<Portal> portals) {
        this.board = board;
        this.roles = roles;
        this.portals = portals;
    }

    /** Commands a robot may not give become WAIT: painters only MOVE, attackers need the option for the kit/PAINT. */
    void filterCommands(List<Robot> robots) {
        for (Robot r : robots) {
            ActionType t = r.getAction().getType();
            boolean painter = roles.isPainter(r.getOwner());
            boolean ok;
            switch (t) {
                case MOVE:
                case WAIT:
                    ok = true;
                    break;
                case PAINT:
                    ok = !painter && roles.attackerPaints;
                    break;
                case BOMB:
                    ok = !painter;
                    break;
                case DASH:
                    ok = !painter && roles.dash;
                    break;
                case BARRIER:
                    ok = !painter && roles.barrier;
                    break;
                case SWAP:
                    ok = !painter && roles.swap;
                    break;
                default:
                    ok = false;
            }
            if (!ok) {
                r.setAction(com.codingame.game.action.Action.WAIT_ACTION);
            }
        }
    }

    Set<Integer> dash(List<Robot> robots, Orders orders) {
        Set<Integer> hit = new LinkedHashSet<>();
        Map<Robot, Integer> moved = new LinkedHashMap<>();
        Map<Robot, Integer> victim = new HashMap<>();
        List<Robot> active = new ArrayList<>();
        for (Robot r : orders.robotsOrdering(ActionType.DASH)) {
            if (r.getDashCooldown() == 0) {
                active.add(r);
                moved.put(r, 0);
            }
        }
        for (int step = 0; step < roles.dashRange && !active.isEmpty(); step++) {
            Map<Point, Robot> occupants = new HashMap<>();
            robots.forEach(r -> occupants.put(r.getPosition(), r));
            Map<Robot, Point> wanted = new LinkedHashMap<>();
            List<Robot> next = new ArrayList<>();
            for (Robot r : active) {
                Point to = r.getPosition().add(r.getAction().getDirection());
                if (!board.isWalkable(to)) {
                    continue;
                }
                Robot there = occupants.get(to);
                if (there != null) {
                    if (there.getTeam() != r.getTeam()) {
                        hit.add(there.getId());
                        victim.put(r, there.getId());
                    }
                    continue;
                }
                wanted.put(r, to);
            }
            Map<Point, Integer> demand = new HashMap<>();
            wanted.values().forEach(p -> demand.merge(p, 1, Integer::sum));
            wanted.forEach((r, to) -> {
                if (demand.get(to) == 1) {
                    next.add(r);
                }
            });
            for (Robot r : next) {
                r.setPosition(wanted.get(r));
                r.setFacing(r.getAction().getDirection());
                moved.merge(r, 1, Integer::sum);
            }
            active = next;
        }
        for (Robot r : moved.keySet()) {
            if (moved.get(r) > 0 || victim.containsKey(r)) {
                report.dashUsers.add(r.getId());
                report.dashes.add(new int[] {r.getId(), moved.get(r), victim.getOrDefault(r, -1)});
            }
        }
        report.tackled.addAll(hit);
        return hit;
    }

    void swap(List<Robot> robots, Orders orders) {
        Set<Robot> used = new HashSet<>();
        for (Robot r : orders.robotsOrdering(ActionType.SWAP)) {
            if (r.getSwapCooldown() > 0) {
                continue;
            }
            Robot best = null;
            for (Robot p : robots) {
                if (p.getTeam() == r.getTeam() && roles.isPainter(p.getOwner()) && !used.contains(p)) {
                    int d = p.getPosition().manhattan(r.getPosition());
                    if (best == null || d < best.getPosition().manhattan(r.getPosition())) {
                        best = p;
                    }
                }
            }
            if (best == null) {
                continue;
            }
            used.add(best);
            Point a = r.getPosition();
            r.setPosition(best.getPosition());
            best.setPosition(a);
            report.swapUsers.add(r.getId());
            report.swaps.add(new int[] {r.getId(), best.getId()});
        }
    }

    void barrier(List<Robot> robots, Orders orders, List<Bomb> bombs) {
        for (Robot r : orders.robotsOrdering(ActionType.BARRIER)) {
            if (r.getBarrierCooldown() > 0 || barriers.stream().anyMatch(b -> b.owner == r.getId())) {
                continue;
            }
            Point to = r.getPosition().add(r.getAction().getDirection());
            if (!board.isWalkable(to) || robots.stream().anyMatch(o -> o.getPosition().equals(to))
                    || bombs.stream().anyMatch(b -> b.getPosition().equals(to))
                    || portals.stream().anyMatch(p -> p.getPosition().equals(to))) {
                continue;
            }
            barriers.add(new Barrier(to, board.get(to), r.getId(), roles.barrierTurns));
            board.set(to, Cell.WALL);
            report.barrierUsers.add(r.getId());
            report.barriers.add(new int[] {r.getId(), to.getX(), to.getY()});
        }
    }

    /** End of turn: barriers placed earlier lose a turn, expired ones give their square back. */
    void tick() {
        barriers.removeIf(b -> {
            if (b.fresh) {
                b.fresh = false;
                return false;
            }
            b.turns--;
            if (b.turns <= 0) {
                board.set(b.point, b.under);
                return true;
            }
            return false;
        });
    }

    void clearBarriers() {
        barriers.forEach(b -> board.set(b.point, b.under));
        barriers.clear();
    }

    int activeBarriers() {
        return barriers.size();
    }
}
