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

    void beforeTurn(GameState state) {
        turn++;
        Board b = state.getBoard();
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
                boolean boxed = true, barrierNear = false;
                for (Direction d : Direction.values()) {
                    Point n = r.getPosition().add(d);
                    if (b.isWalkable(n)) {
                        boxed = false;
                    } else if (b.inBounds(n) && !origWall[n.getY()][n.getX()]) {
                        barrierNear = true;
                    }
                }
                if (boxed) {
                    g.x[t][Lab.Agg.BOXED]++;
                    if (barrierNear) {
                        g.x[t][Lab.Agg.BOXED_BAR]++;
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
        for (Robot r : state.getRobots()) {
            if (r.getOwner() < 2) {
                int m = maxStreak.getOrDefault(r.getId(), 0);
                g.x[r.getTeam()][Lab.Agg.MAXSTUN] = Math.max(g.x[r.getTeam()][Lab.Agg.MAXSTUN], m);
                g.x[r.getTeam()][Lab.Agg.LOCK] = Math.max(g.x[r.getTeam()][Lab.Agg.LOCK], m >= 6 ? 1 : 0);
            }
        }
    }
}
