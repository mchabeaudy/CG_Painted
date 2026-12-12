package com.codingame.game.lab;

/**
 * Duo-paint team bot (one robot per player): the two allies meet and then sweep the map side by
 * side, both painting when the line of 4 squares of a duo paint is worth it, and shifting together
 * (same direction, so that both compute the same plan without talking). Falls back to the boss
 * engine when the ally is stunned, far away or nothing is worth a duo nearby.
 */
public class PairBot extends ParamBot {

    /** Distance under which the allies walk to each other. */
    final int rendezvous;
    /** Minimum value of the 4-square line to paint as a duo. */
    final double duoMin;

    public PairBot(Config cfg, int rendezvous, double duoMin) {
        super(cfg);
        this.rendezvous = rendezvous;
        this.duoMin = duoMin;
    }

    @Override
    String decide(int r, int[][] teamDist) {
        int[] me = robots[r];
        if (me[4] > 0 || v.k != 1) {
            return super.decide(r, teamDist);
        }
        int ally = -1;
        for (int i = 0; i < robots.length; i++) {
            if (robots[i][1] == 1) {
                ally = i;
            }
        }
        if (ally < 0 || robots[ally][4] > 0) {
            return super.decide(r, teamDist);
        }
        int cur = me[3] * width + me[2];
        int ac = robots[ally][3] * width + robots[ally][2];
        if (danger[cur]) {
            return super.decide(r, teamDist);
        }
        int[] dist = new int[cells], first = new int[cells];
        bfs(cur, false, dist, first);
        if (dist[ac] == 1 && Math.abs(me[2] - robots[ally][2]) + Math.abs(me[3] - robots[ally][3]) == 1) {
            if (line(cur, ac) >= duoMin) {
                reserved[cur] = true;
                return "PAINT";
            }
            int d = bestShift(cur, ac);
            if (d >= 0) {
                int dest = step(cur, d);
                reserved[dest] = true;
                return "MOVE " + DIRS[d];
            }
            return super.decide(r, teamDist);
        }
        if (dist[ac] > 0 && dist[ac] <= rendezvous) {
            if (me[0] < robots[ally][0]) {
                int d = first[ac];
                return "MOVE " + DIRS[d];
            }
            if (val[cur] > 0) {
                return "PAINT";
            }
            return "WAIT";
        }
        return super.decide(r, teamDist);
    }

    double at(int x, int y) {
        return inside(x, y) && !wall[y * width + x] ? val[y * width + x] : 0;
    }

    /** Value of the duo line through a and b (adjacent): a-d, a, b, b+d. Symmetric in a and b. */
    double line(int a, int b) {
        int ax = a % width, ay = a / width, bx = b % width, by = b / width;
        int dx = bx - ax, dy = by - ay;
        return at(ax - dx, ay - dy) + val[a] + val[b] + at(bx + dx, by + dy);
    }

    /** First direction of the best joint shift (both robots move the same way), -1 if none pays. */
    int bestShift(int a, int b) {
        double best = 0;
        int bestDir = -1;
        int[] qa = new int[4096], qb = new int[4096], qd = new int[4096], qf = new int[4096];
        java.util.HashSet<Long> seen = new java.util.HashSet<>();
        int head = 0, tail = 0;
        qa[tail] = a;
        qb[tail] = b;
        qd[tail] = 0;
        qf[tail++] = -1;
        seen.add((long) a * cells + b);
        while (head < tail) {
            int pa = qa[head], pb = qb[head], depth = qd[head], f = qf[head];
            head++;
            if (depth > 0) {
                double l = line(pa, pb);
                double score = l / (depth + 1);
                if (l >= duoMin && score > best + 1e-9) {
                    best = score;
                    bestDir = f;
                }
            }
            if (depth == 5) {
                continue;
            }
            for (int d = 0; d < 4; d++) {
                int ax = pa % width + DX[d], ay = pa / width + DY[d];
                int bx = pb % width + DX[d], by = pb / width + DY[d];
                if (!inside(ax, ay) || !inside(bx, by) || wall[ay * width + ax] || wall[by * width + bx]) {
                    continue;
                }
                int na = ay * width + ax, nb = by * width + bx;
                if (depth == 0 && (occupied(na, a, b) || occupied(nb, a, b))) {
                    continue;
                }
                if (portalExit[na] >= 0 || portalExit[nb] >= 0) {
                    continue;
                }
                long key = (long) na * cells + nb;
                if (seen.add(key) && tail < qa.length) {
                    qa[tail] = na;
                    qb[tail] = nb;
                    qd[tail] = depth + 1;
                    qf[tail++] = depth == 0 ? d : f;
                }
            }
        }
        return bestDir;
    }

    boolean occupied(int c, int a, int b) {
        return occupant[c] >= 0 && c != a && c != b;
    }
}
