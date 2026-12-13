package com.codingame.game.lab;

import com.codingame.game.model.Board;
import com.codingame.game.model.Direction;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Point;
import com.codingame.game.model.Robot;
import com.codingame.game.model.RoleReport;
import com.codingame.game.model.TurnResult;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.PaintEvent;
import java.util.HashMap;
import java.util.Map;

/** Roles variant (exp4): per game statistics of painters, attackers and the kit (indices: Lab.Agg.XN). */
final class RoleStats {

    final Lab.Game g;
    final boolean[][] origWall;
    final Map<Integer, Integer> streak = new HashMap<>();
    final Map<Integer, Integer> maxStreak = new HashMap<>();
    final Point[][] painterSpawn = new Point[2][];
    int turn;
    int endCrates;

    RoleStats(GameState state, Lab.Game g, int k) {
        this.g = g;
        Board b = state.getBoard();
        origWall = new boolean[b.getHeight()][b.getWidth()];
        for (Point p : b.points()) {
            origWall[p.getY()][p.getX()] = !b.isWalkable(p);
        }
        for (int t = 0; t < 2; t++) {
            painterSpawn[t] = state.robotsOf(t).stream().map(Robot::getPosition).toArray(Point[]::new);
        }
    }

    int component(Board b, Point from) {
        java.util.Set<Point> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<Point> q = new java.util.ArrayDeque<>();
        q.add(from);
        seen.add(from);
        while (!q.isEmpty()) {
            Point p = q.poll();
            for (Direction d : Direction.values()) {
                Point n = p.add(d);
                if (b.isWalkable(n) && seen.add(n)) {
                    q.add(n);
                }
            }
        }
        return seen.size();
    }

    void beforeTurn(GameState state) {
        turn++;
        Board b = state.getBoard();
        java.util.List<int[]> crates = state.crates();
        int open = 0;
        if (LabRules.CRATES > 0) {
            for (Point p : b.points()) {
                open += b.isWalkable(p) ? 1 : 0;
            }
            g.x[0][Lab.Agg.CRATE_TURNS]++;
            g.x[1][Lab.Agg.CRATE_TURNS]++;
            Point any = state.getRobots().get(0).getPosition();
            if (component(b, any) < open) {
                g.x[0][Lab.Agg.SPLIT]++;
                g.x[1][Lab.Agg.SPLIT]++;
            }
        }
        for (Robot r : state.getRobots()) {
            int t = r.getTeam();
            if (r.getOwner() < 2) {
                g.x[t][Lab.Agg.PTURNS]++;
                boolean st = r.isStunned();
                if (st && streak.getOrDefault(r.getId(), 0) == 0) {
                    g.x[t][Lab.Agg.EPIS]++;
                }
                int s = st ? streak.merge(r.getId(), 1, Integer::sum) : 0;
                streak.put(r.getId(), s);
                maxStreak.merge(r.getId(), s, Math::max);
                if (st) {
                    g.x[t][Lab.Agg.PSTUN_TURNS]++;
                }
                if (LabRules.CRATES > 0 && component(b, r.getPosition()) < 0.6 * open) {
                    g.x[t][Lab.Agg.CONF_P]++;
                }
                boolean boxed = true, barrierNear = false, crateNear = false;
                for (Direction d : Direction.values()) {
                    Point n = r.getPosition().add(d);
                    if (b.isWalkable(n)) {
                        boxed = false;
                    } else if (b.inBounds(n) && !origWall[n.getY()][n.getX()]) {
                        barrierNear = true;
                        for (int[] c : crates) {
                            crateNear |= c[0] == n.getX() && c[1] == n.getY();
                        }
                    }
                }
                if (boxed) {
                    g.x[t][Lab.Agg.BOXED]++;
                    if (barrierNear) {
                        g.x[t][Lab.Agg.BOXED_BAR]++;
                    }
                    if (crateNear) {
                        g.x[t][Lab.Agg.BOXED_CRATE]++;
                    }
                }
            } else {
                g.x[t][Lab.Agg.ATURNS]++;
                if (r.isStunned()) {
                    g.x[t][Lab.Agg.ASTUN_TURNS]++;
                }
                if (turn > 10) {
                    for (Point sp : painterSpawn[1 - t]) {
                        if (sp.manhattan(r.getPosition()) <= 3) {
                            g.x[t][Lab.Agg.CAMP]++;
                            break;
                        }
                    }
                }
            }
        }
    }

    void afterTurn(GameState state, TurnResult r, int turn) {
        RoleReport rep = state.roleReport();
        endCrates = state.crates().size();
        for (Explosion e : r.getExplosions()) {
            for (int id : e.getStunnedRobotIds()) {
                Robot v = state.getRobot(id);
                if (v.getOwner() < 2 && !com.codingame.game.model.Rules.sameTeam(v.getOwner(), e.getPlayer())) {
                    g.x[v.getTeam()][Lab.Agg.PSTUN_BOMB]++;
                }
                if (v.getOwner() >= 2 && !com.codingame.game.model.Rules.sameTeam(v.getOwner(), e.getPlayer())) {
                    g.x[v.getTeam()][Lab.Agg.ASTUN_BOMB]++;
                }
            }
        }
        for (int[] d : rep.dashes) {
            int t = state.getRobot(d[0]).getTeam();
            g.x[t][Lab.Agg.DASH]++;
            if (d[2] >= 0) {
                g.x[t][Lab.Agg.TACKLE]++;
                Robot v = state.getRobot(d[2]);
                g.x[v.getTeam()][v.getOwner() < 2 ? Lab.Agg.PSTUN_DASH : Lab.Agg.ASTUN_DASH]++;
            }
        }
        rep.barriers.forEach(b -> g.x[state.getRobot(b[0]).getTeam()][Lab.Agg.BARRIER]++);
        rep.pushes.forEach(p -> g.x[state.getRobot(p[0]).getTeam()][Lab.Agg.PUSH]++);
        for (int[] d : rep.crateDamage) {
            g.x[d[0]][Lab.Agg.DMG_HIT + d[1]]++;
            g.x[d[0]][Lab.Agg.DESTROYED] += d[4];
        }
        g.x[0][Lab.Agg.WASTED_HIT] += rep.wastedHits;
        rep.swaps.forEach(s -> g.x[state.getRobot(s[0]).getTeam()][Lab.Agg.SWAP]++);
        for (PaintEvent e : r.getPaints()) {
            if (e.getPlayer() < 2 && !e.isDuo()) {
                g.x[Rules_team(e.getPlayer())][Lab.Agg.PPAINTS]++;
                if (!e.isPainted()) {
                    g.x[Rules_team(e.getPlayer())][Lab.Agg.PWASTED]++;
                }
            }
        }
    }

    static int Rules_team(int p) {
        return p % 2;
    }

    void finish(GameState state) {
        g.x[0][Lab.Agg.CRATE_END] = g.x[1][Lab.Agg.CRATE_END] = endCrates;
        for (Robot r : state.getRobots()) {
            if (r.getOwner() < 2) {
                int m = maxStreak.getOrDefault(r.getId(), 0);
                g.x[r.getTeam()][Lab.Agg.MAXSTUN] = Math.max(g.x[r.getTeam()][Lab.Agg.MAXSTUN], m);
                g.x[r.getTeam()][Lab.Agg.LOCK] = Math.max(g.x[r.getTeam()][Lab.Agg.LOCK], m >= 6 ? 1 : 0);
            }
        }
    }
}
