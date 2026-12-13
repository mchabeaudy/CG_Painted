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

    /** Crates variant: a block with hit points standing on a square (the board shows a wall there). */
    private static final class Crate {
        Point point;
        Cell under;
        int hp;

        Crate(Point point, Cell under, int hp) {
            this.point = point;
            this.under = under;
            this.hp = hp;
        }
    }

    private final List<Crate> crates = new ArrayList<>();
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
                case HIT:
                    ok = !painter && roles.crates.enabled;
                    break;
                default:
                    ok = false;
            }
            if (!ok) {
                r.setAction(com.codingame.game.action.Action.WAIT_ACTION);
            }
        }
    }

    // ------------------------------------------------------------------ crates

    /** Puts a crate on a walkable square (setup). */
    void placeCrate(Point p, int hp) {
        crates.add(new Crate(p, board.get(p), hp));
        board.set(p, Cell.WALL);
    }

    private Crate crateAt(Point p) {
        for (Crate c : crates) {
            if (c.point.equals(p)) {
                return c;
            }
        }
        return null;
    }

    /** Crates as {x, y, hp}. */
    List<int[]> crateList() {
        List<int[]> list = new ArrayList<>();
        for (Crate c : crates) {
            list.add(new int[] {c.point.getX(), c.point.getY(), c.hp});
        }
        return list;
    }

    private void damage(Crate c, int team, int source) {
        c.hp--;
        boolean dead = c.hp <= 0;
        report.crateDamage.add(new int[] {team, source, c.point.getX(), c.point.getY(), dead ? 1 : 0});
        if (dead) {
            board.set(c.point, c.under);
            crates.remove(c);
        }
    }

    /**
     * Start of the turn, before movement: HIT dir hits the adjacent crate; then every attacker whose MOVE enters a
     * crate pushes it one square when the square behind is free (no wall, crate, robot, bomb or portal). Two pushes
     * on the same crate, or two crates pushed to the same square: nobody moves. The pusher then walks into the
     * vacated square through the normal movement rules.
     */
    void crateActions(List<Robot> robots, List<Bomb> bombs) {
        if (crates.isEmpty() && robots.stream().noneMatch(r -> r.getAction().getType() == ActionType.HIT)) {
            return;
        }
        for (Robot r : robots) {
            if (r.isStunned() || r.getAction().getType() != ActionType.HIT) {
                continue;
            }
            Crate c = crateAt(r.getPosition().add(r.getAction().getDirection()));
            if (c == null) {
                report.wastedHits++;
            } else {
                damage(c, r.getTeam(), 0);
            }
        }
        if (!roles.crates.push) {
            return;
        }
        Map<Crate, List<Robot>> pushers = new LinkedHashMap<>();
        for (Robot r : robots) {
            if (r.isStunned() || r.getAction().getType() != ActionType.MOVE || r.getAction().getDirection() == null
                    || roles.isPainter(r.getOwner())) {
                continue;
            }
            Crate c = crateAt(r.getPosition().add(r.getAction().getDirection()));
            if (c != null) {
                pushers.computeIfAbsent(c, k -> new ArrayList<>()).add(r);
            }
        }
        Map<Point, List<Crate>> targets = new LinkedHashMap<>();
        Map<Crate, Robot> pusherOf = new HashMap<>();
        for (Map.Entry<Crate, List<Robot>> e : pushers.entrySet()) {
            if (e.getValue().size() != 1) {
                continue;
            }
            Robot r = e.getValue().get(0);
            Point to = e.getKey().point.add(r.getAction().getDirection());
            if (!board.isWalkable(to) || robots.stream().anyMatch(o -> o.getPosition().equals(to))
                    || bombs.stream().anyMatch(b -> b.getPosition().equals(to))
                    || portals.stream().anyMatch(p -> p.getPosition().equals(to))) {
                continue;
            }
            targets.computeIfAbsent(to, k -> new ArrayList<>()).add(e.getKey());
            pusherOf.put(e.getKey(), r);
        }
        for (Map.Entry<Point, List<Crate>> e : targets.entrySet()) {
            if (e.getValue().size() != 1) {
                continue;
            }
            Crate c = e.getValue().get(0);
            Point from = c.point;
            board.set(from, c.under);
            c.under = board.get(e.getKey());
            c.point = e.getKey();
            board.set(c.point, Cell.WALL);
            report.pushes.add(new int[] {pusherOf.get(c).getId(), from.getX(), from.getY(), c.point.getX(),
                    c.point.getY()});
        }
    }

    /** Bombs exploding against a crate (cause WALL, the next square in the travel direction) damage it. */
    void bombHits(List<BombPhase.Blast> blasts) {
        for (BombPhase.Blast b : blasts) {
            if (b.cause() == com.codingame.game.model.event.Explosion.Cause.WALL) {
                Crate c = crateAt(b.impact().add(b.direction()));
                if (c != null) {
                    damage(c, Rules.team(b.bomb().getOwner()), 1);
                }
            }
        }
    }

    void clearCrates() {
        crates.forEach(c -> board.set(c.point, c.under));
        crates.clear();
    }

    Set<Integer> dash(List<Robot> robots, Orders orders) {
        Set<Integer> hit = new LinkedHashSet<>();
        Map<Robot, Integer> moved = new LinkedHashMap<>();
        Map<Robot, Integer> victim = new HashMap<>();
        List<Robot> active = new ArrayList<>();
        Set<Robot> crateDashers = new HashSet<>();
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
                Crate crate = crateAt(to);
                if (crate != null) {
                    damage(crate, r.getTeam(), 2);
                    crateDashers.add(r);
                    continue;
                }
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
            if (moved.get(r) > 0 || victim.containsKey(r) || crateDashers.contains(r)) {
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
