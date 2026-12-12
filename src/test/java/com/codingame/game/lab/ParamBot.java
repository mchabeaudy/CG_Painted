package com.codingame.game.lab;

import com.codingame.game.model.Rules;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * The boss engine (tools/bosses/Boss.template.java) as an instance with knobs, so that one engine
 * gives a whole pool of play styles. {@code ParamBot.boss(level)} plays exactly like
 * config/levelN/Boss.java (checked by {@code Lab validate}).
 */
public class ParamBot implements LabBot {

    /** Play style knobs. */
    public static final class Config implements Cloneable {

        public int level = 2;
        public boolean bombs = true, dodge = true, teamwork = false, duo = false, relay = false;
        public double enemyValue = 2;
        /** Minimum cone value of a paint bomb (painting is worth 1 per turn). */
        public double bombMin = 2.5;
        public double foreignRegion = 0.4;
        /** Multiplier of the bonus for hitting an enemy robot (0: never aims at robots). */
        public double hitScale = 1;
        /** Fires at any non-stunned enemy robot in a straight free line as soon as possible. */
        public boolean hunter = false;
        /** Only fires bombs at robots (no paint bombs). */
        public boolean onlyHits = false;
        /** Squares of the enemy half are worth this (camper/defender: 0). */
        public double enemyHalf = 1;
        /** Throws bombs at allies within 2 squares so that they relay them to a better lane. */
        public boolean pass = false;
        /** Walks next to a stunned ally to wake it up. */
        public boolean wake = false;
        /** Probability of a random move. */
        public double noise = 0;
        /** Only bombs from the square it stands on (never walks to a bomb spot). */
        public boolean localBomb = false;
        /** Amplifier variant (exp3, -Damp): bomb through teammates for a charged cone, stay to let team bombs pass. */
        public boolean amp = LabRules.AMP;
        /** Amplifier variant: deliberately walk into the lane of a teammate about to bomb, and bomb from non-local
         * squares when the lane goes through a teammate. */
        public boolean ampTeam = false;
        /** Weight of an amplifier spot (gain of the ally's charged bomb) against painting. */
        public double ampWeight = 0.7;
        /** Amplifier variant: also walk to a bomb spot whose lane goes through a teammate (non-local bomb). */
        public boolean ampWalk = false;
        /** Amplifier variant: stay on the square while a team bomb is about to roll through it. */
        public boolean ampStay = true;
        /** Amplifier variant: aim lanes through teammates (charged cone); false: teammates block lanes as today. */
        public boolean ampAim = true;
        /** Amplifier variant: share of the extra value of a charged cone counted when aiming (the ally may move). */
        public double ampTrust = 1;
        public long seed = 1;

        public Config copy() {
            try {
                return (Config) clone();
            } catch (CloneNotSupportedException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    public static Config bossConfig(int level) {
        Config c = new Config();
        c.level = level;
        c.bombs = level >= 2;
        c.dodge = level >= 2;
        c.teamwork = level >= 3;
        c.duo = level >= 3;
        c.relay = level >= 3;
        c.enemyValue = 2;
        c.localBomb = level >= 2;
        return c;
    }

    public static ParamBot boss(int level) {
        return new ParamBot(bossConfig(level));
    }

    static final int MAX_LANE = 14;
    static final int[] DX = View.DX, DY = View.DY;
    static final String[] DIRS = View.DIRS;

    final Config cfg;
    final View v = new View();
    final Random random;
    int width, height, cells;
    int[] portalExit, occupant;
    boolean[] wall;
    char[] owner;
    int[][] robots, bombs;

    double[] val;
    boolean[] danger, reserved;
    double[] bombValue;
    int[] bombDir, bombFuse, bombCharge;
    double[] ampSpot;

    public ParamBot(Config cfg) {
        this.cfg = cfg;
        this.random = new Random(cfg.seed);
    }

    @Override
    public void init(List<String> initLines) {
        v.init(initLines);
        width = v.width;
        height = v.height;
        cells = v.cells;
        portalExit = v.portalExit;
    }

    @Override
    public List<String> turn(List<String> lines) {
        v.parse(lines);
        wall = v.wall;
        owner = v.owner;
        occupant = v.occupant;
        robots = v.robots;
        bombs = v.bombs;
        return play();
    }

    /** True if the square is on the half of the map of the opposing team (team 0 spawns on the left). */
    boolean enemyHalf(int c) {
        int x = c % width;
        int mid = width / 2;
        return v.myId % 2 == 0 ? x > mid : x < mid;
    }

    double baseValue(int c) {
        if (wall[c] || owner[c] == '0') {
            return 0;
        }
        double value = owner[c] == '1' ? cfg.enemyValue : 1;
        return enemyHalf(c) ? value * cfg.enemyHalf : value;
    }

    List<String> play() {
        val = new double[cells];
        for (int c = 0; c < cells; c++) {
            val[c] = baseValue(c);
        }
        danger = new boolean[cells];
        reserved = new boolean[cells];
        for (int[] b : bombs) {
            if (LabRules.AMP) {
                List<Integer> path = new ArrayList<>();
                int[] sim = simulate(b, Rules.BOMB_SPEED, path, -1);
                if (b[1] >= 2) {
                    path.forEach(c -> danger[c] = true);
                }
                if (sim[0] >= 0) {
                    danger[sim[0]] = true;
                }
                if (cfg.bombs && b[1] <= 1) {
                    int[] end = simulate(b, 200, null, -1);
                    if (end[0] >= 0) {
                        for (int c : cone(end[0], b[4], end[1])) {
                            val[c] = 0;
                        }
                    }
                }
                continue;
            }
            for (int c : bombPath(b, Rules.BOMB_SPEED)) {
                danger[c] = true;
            }
            if (cfg.bombs && b[1] <= 1) {
                claim(b);
            }
        }
        List<Integer> mine = new ArrayList<>();
        for (int i = 0; i < robots.length; i++) {
            if (robots[i][1] == 0) {
                mine.add(i);
            }
        }
        mine.sort((a, b) -> Integer.compare(robots[a][0], robots[b][0]));
        int[][] teamDist = teamDistances();
        List<String> out = new ArrayList<>();
        for (int r : mine) {
            out.add(decide(r, teamDist));
        }
        return out;
    }

    void claim(int[] bomb) {
        int x = bomb[2], y = bomb[3], d = bomb[4], fuse = bomb[5];
        int steps = 0;
        int cur = y * width + x;
        while (fuse < 0 || steps < fuse) {
            int nx = cur % width + DX[d], ny = cur / width + DY[d];
            if (!inside(nx, ny) || wall[ny * width + nx]) {
                break;
            }
            cur = ny * width + nx;
            steps++;
            if (occupant[cur] >= 0) {
                break;
            }
        }
        for (int c : cone(cur, d)) {
            val[c] = 0;
        }
    }

    /** True when a bomb of this (relative) owner passes through a robot of that owner (amplifier variant). */
    static boolean passes(int bombOwner, int robotOwner) {
        return LabRules.AMP && (bombOwner <= 1) == (robotOwner <= 1);
    }

    /**
     * Amplifier variant: rolls an existing bomb up to steps squares. Returns {explosion square or -1, charge,
     * last square}; path (if not null) gets the squares entered. stayOff: robot index treated as absent.
     */
    int[] simulate(int[] b, int steps, List<Integer> path, int stayOff) {
        int cur = b[3] * width + b[2];
        int charge = b[6];
        int fuse = b[5];
        for (int i = 0; i < steps; i++) {
            int nx = cur % width + DX[b[4]], ny = cur / width + DY[b[4]];
            if (!inside(nx, ny) || wall[ny * width + nx]) {
                return new int[] {cur, charge, cur};
            }
            cur = ny * width + nx;
            if (path != null) {
                path.add(cur);
            }
            int o = occupant[cur];
            boolean fuseOut = fuse >= 0 && i + 1 >= fuse;
            if (o >= 0 && o != stayOff) {
                if (!passes(b[1], robots[o][1])) {
                    return new int[] {cur, charge, cur};
                }
                charge = Math.min(LabRules.MAX_CHARGE, charge + 1);
            }
            if (fuseOut) {
                return new int[] {cur, charge, cur};
            }
        }
        return new int[] {-1, charge, cur};
    }

    /** Robot index on p for lane scans: extra = square where robot 'me' is assumed to stand, ignore = absent robot. */
    int occ(int p, int extra, int me, int ignore) {
        if (p == extra) {
            return me;
        }
        int o = occupant[p];
        return o == ignore ? -1 : o;
    }

    /**
     * Amplifier variant: best bomb of robot self from c in direction d, rolling through teammates (charged).
     * Returns {value, fuse, charge}; value -1e9 if none.
     */
    double[] scanLane(int c, int d, int startCharge, int self, int extra, int me, int ignore) {
        double[] best = {-1e9, 0, 0};
        int p = c;
        int charge = startCharge;
        for (int n = 1; n <= MAX_LANE; n++) {
            int nx = p % width + DX[d], ny = p / width + DY[d];
            if (!inside(nx, ny) || wall[ny * width + nx]) {
                break;
            }
            p = ny * width + nx;
            int oi = occ(p, extra, me, ignore);
            if (oi >= 0 && oi != self) {
                int[] o = robots[oi];
                if (o[1] <= 1) {
                    if (cfg.amp && cfg.ampAim) {
                        charge = Math.min(LabRules.MAX_CHARGE, charge + 1);
                        continue; // never end the fuse on a teammate (it would be hit)
                    }
                    double value = -8;
                    for (int q : cone(p, d, charge)) {
                        value += val[q];
                    }
                    if (value > best[0]) {
                        best = new double[] {value, n, charge};
                    }
                    break;
                }
                double value = cfg.hitScale * (o[4] > 0 ? 3 : n <= 2 ? 1.5 : 0.6);
                boolean robotTarget = o[4] == 0;
                value += coneValue(p, d, charge);
                if (cfg.onlyHits && !robotTarget) {
                    value = -1e9;
                }
                if (value > best[0]) {
                    best = new double[] {value, n, charge};
                }
                break;
            }
            if (cfg.onlyHits) {
                continue;
            }
            double value = coneValue(p, d, charge);
            if (value > best[0]) {
                best = new double[] {value, n, charge};
            }
        }
        return best;
    }

    /** Value of a cone; the extra squares of a charged cone count ampTrust. */
    double coneValue(int p, int d, int charge) {
        double plain = 0;
        for (int q : cone(p, d)) {
            plain += val[q];
        }
        if (charge == 0) {
            return plain;
        }
        double full = 0;
        for (int q : cone(p, d, charge)) {
            full += val[q];
        }
        return plain + cfg.ampTrust * (full - plain);
    }

    List<Integer> bombPath(int[] b, int steps) {
        List<Integer> path = new ArrayList<>();
        int cur = b[3] * width + b[2];
        for (int i = 0; i < steps; i++) {
            if (b[5] >= 0 && i >= b[5]) {
                break;
            }
            int nx = cur % width + DX[b[4]], ny = cur / width + DY[b[4]];
            if (!inside(nx, ny) || wall[ny * width + nx]) {
                break;
            }
            cur = ny * width + nx;
            path.add(cur);
            if (occupant[cur] >= 0) {
                break;
            }
        }
        return path;
    }

    boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    List<Integer> cone(int p, int d) {
        return LabRules.cone(p, d, width, height, wall);
    }

    List<Integer> cone(int p, int d, int charge) {
        return LabRules.cone(p, d, charge, width, height, wall);
    }

    void bfs(int start, boolean avoidRobots, int[] dist, int[] first) {
        Arrays.fill(dist, -1);
        Arrays.fill(first, -1);
        int[] queue = new int[cells];
        int head = 0, tail = 0;
        queue[tail++] = start;
        dist[start] = 0;
        while (head < tail) {
            int c = queue[head++];
            int x = c % width, y = c / width;
            for (int d = 0; d < 4; d++) {
                int nx = x + DX[d], ny = y + DY[d];
                if (!inside(nx, ny) || wall[ny * width + nx]) {
                    continue;
                }
                int n = ny * width + nx;
                if (avoidRobots && c == start && (occupant[n] >= 0 || reserved[n])) {
                    continue;
                }
                if (portalExit[n] >= 0) {
                    n = portalExit[n];
                }
                if (dist[n] >= 0) {
                    continue;
                }
                dist[n] = dist[c] + 1;
                first[n] = c == start ? d : first[c];
                queue[tail++] = n;
            }
        }
    }

    int[][] teamDistances() {
        int[][] result = new int[robots.length][];
        for (int i = 0; i < robots.length; i++) {
            if (robots[i][1] <= 1) {
                int[] dist = new int[cells];
                bfs(robots[i][3] * width + robots[i][2], false, dist, new int[cells]);
                for (int c = 0; c < cells; c++) {
                    if (dist[c] >= 0) {
                        dist[c] += robots[i][4];
                    }
                }
                result[i] = dist;
            }
        }
        return result;
    }

    void computeBombValues(int self) {
        bombValue = new double[cells];
        bombDir = new int[cells];
        bombFuse = new int[cells];
        bombCharge = new int[cells];
        Arrays.fill(bombValue, -1e9);
        if (LabRules.AMP) {
            for (int c = 0; c < cells; c++) {
                if (wall[c]) {
                    continue;
                }
                for (int d = 0; d < 4; d++) {
                    double[] lane = scanLane(c, d, 0, self, -1, -1, -1);
                    if (lane[0] > bombValue[c]) {
                        bombValue[c] = lane[0];
                        bombDir[c] = d;
                        bombFuse[c] = (int) lane[1];
                        bombCharge[c] = (int) lane[2];
                    }
                }
            }
            return;
        }
        for (int c = 0; c < cells; c++) {
            if (wall[c]) {
                continue;
            }
            for (int d = 0; d < 4; d++) {
                int p = c;
                for (int n = 1; n <= MAX_LANE; n++) {
                    int nx = p % width + DX[d], ny = p / width + DY[d];
                    if (!inside(nx, ny) || wall[ny * width + nx]) {
                        break;
                    }
                    p = ny * width + nx;
                    double bonus = 0;
                    boolean stop = false;
                    boolean robotTarget = false;
                    if (occupant[p] >= 0 && occupant[p] != self) {
                        int[] o = robots[occupant[p]];
                        stop = true;
                        if (o[1] <= 1) {
                            bonus = cfg.pass && n <= 2 && o[4] == 0 ? passValue(p, d) : -8;
                        } else {
                            bonus = cfg.hitScale * (o[4] > 0 ? 3 : n <= 2 ? 1.5 : 0.6);
                            robotTarget = o[4] == 0;
                        }
                    }
                    double value = bonus;
                    if (!(cfg.pass && stop && occupant[p] >= 0 && robots[occupant[p]][1] <= 1 && bonus > -8)) {
                        for (int q : cone(p, d)) {
                            value += val[q];
                        }
                    }
                    if (cfg.onlyHits && !robotTarget) {
                        value = -1e9;
                    }
                    if (value > bombValue[c]) {
                        bombValue[c] = value;
                        bombDir[c] = d;
                        bombFuse[c] = n;
                    }
                    if (stop) {
                        break;
                    }
                }
            }
        }
    }

    /** Value of a bomb an ally on p relays (best lane from there, not going back). */
    double passValue(int p, int from) {
        double best = 0;
        for (int d = 0; d < 4; d++) {
            if (DX[d] == -DX[from] && DY[d] == -DY[from]) {
                continue;
            }
            int q = p;
            for (int n = 1; n <= MAX_LANE; n++) {
                int nx = q % width + DX[d], ny = q / width + DY[d];
                if (!inside(nx, ny) || wall[ny * width + nx]) {
                    break;
                }
                q = ny * width + nx;
                double value = 0;
                for (int c : cone(q, d)) {
                    value += val[c];
                }
                boolean stop = occupant[q] >= 0;
                if (stop) {
                    value += robots[occupant[q]][1] >= 2 ? 1.5 : -8;
                }
                best = Math.max(best, value);
                if (stop) {
                    break;
                }
            }
        }
        return 0.9 * best;
    }

    String bombCommand(int c) {
        return "BOMB " + DIRS[bombDir[c]] + " " + bombFuse[c];
    }

    void spend(int c) {
        int p = c;
        for (int n = 0; n < bombFuse[c]; n++) {
            p += DX[bombDir[c]] + DY[bombDir[c]] * width;
        }
        for (int q : bombCharge != null ? cone(p, bombDir[c], bombCharge[c]) : cone(p, bombDir[c])) {
            val[q] = 0;
        }
    }

    /** Hunter: direction of a non-stunned enemy robot in a free straight line, or -1. */
    int huntDirection(int cur, int self) {
        int bestD = -1, bestN = 99;
        for (int d = 0; d < 4; d++) {
            int p = cur;
            for (int n = 1; n <= MAX_LANE; n++) {
                int nx = p % width + DX[d], ny = p / width + DY[d];
                if (!inside(nx, ny) || wall[ny * width + nx]) {
                    break;
                }
                p = ny * width + nx;
                if (occupant[p] >= 0 && occupant[p] != self) {
                    int[] o = robots[occupant[p]];
                    if (o[1] >= 2 && o[4] == 0 && n < bestN) {
                        bestN = n;
                        bestD = d;
                    }
                    break;
                }
            }
        }
        return bestD;
    }

    String decide(int r, int[][] teamDist) {
        int[] me = robots[r];
        int cur = me[3] * width + me[2];
        if (me[4] > 0) {
            reserved[cur] = true;
            return "WAIT";
        }
        if (cfg.noise > 0 && random.nextDouble() < cfg.noise) {
            String m = "MOVE " + DIRS[random.nextInt(4)];
            return m;
        }
        if (cfg.bombs) {
            computeBombValues(r);
        }
        if (LabRules.AMP && cfg.bombs) {
            String a = ampDecision(r, cur);
            if (a != null) {
                return a;
            }
        }
        if (cfg.relay && !LabRules.AMP) {
            for (int[] b : bombs) {
                if (b[1] <= 1 && bombPath(b, Rules.BOMB_SPEED).contains(cur) && firstRobotOnPath(b) == r) {
                    reserved[cur] = true;
                    String cmd = bombCommand(cur);
                    spend(cur);
                    return cmd;
                }
            }
        }
        if (cfg.bombs && cfg.hunter && me[5] == 0) {
            int d = huntDirection(cur, r);
            if (d >= 0) {
                reserved[cur] = true;
                return "BOMB " + DIRS[d];
            }
        }
        if (cfg.wake) {
            String w = wakeMove(r, cur);
            if (w != null) {
                return w;
            }
        }
        int[] dist = new int[cells], first = new int[cells];
        bfs(cur, true, dist, first);
        double[] weight = new double[cells];
        Arrays.fill(weight, 1);
        for (int c = 0; c < cells; c++) {
            int best = -1;
            for (int i = 0; i < robots.length; i++) {
                if (teamDist[i] != null && teamDist[i][c] >= 0
                        && (best < 0 || teamDist[i][c] < teamDist[best][c]
                        || teamDist[i][c] == teamDist[best][c] && robots[i][0] < robots[best][0])) {
                    best = i;
                }
            }
            if (best == r || best < 0) {
                weight[c] = 1;
            } else if (cfg.level == 1 || dist[c] >= 0 && dist[c] <= 2) {
                weight[c] = 0;
            } else {
                weight[c] = cfg.teamwork ? cfg.foreignRegion : 1;
            }
        }
        ampSpot = LabRules.AMP && cfg.ampTeam && cfg.bombs ? ampSpots(r, cur, dist) : null;
        double duo = cfg.duo ? duoShare(r) : 0;
        double paintHere = Math.max(val[cur], duo);
        int target = -1;
        for (int attempt = 0; attempt < 2 && target < 0; attempt++) {
            if (attempt == 1) {
                Arrays.fill(weight, 1);
            }
            double bestScore = 0;
            for (int c = 0; c < cells; c++) {
                if (dist[c] < 0 || wall[c] || weight[c] == 0) {
                    continue;
                }
                double g = c == cur ? paintHere : val[c];
                if (cfg.bombs && me[5] <= dist[c] && (!cfg.localBomb || c == cur
                        || cfg.ampWalk && bombCharge != null && bombCharge[c] > 0)) {
                    g = Math.max(g, bombValue[c] >= cfg.bombMin ? bombValue[c] : 0);
                }
                if (ampSpot != null && ampSpot[c] > 0) {
                    g = Math.max(g, cfg.ampWeight * ampSpot[c]);
                }
                double score = g * weight[c] / (dist[c] + 1) - dist[c] * 1e-4;
                if (g > 0 && score > bestScore) {
                    bestScore = score;
                    target = c;
                }
            }
        }
        String command;
        int destination = cur;
        if (target == cur) {
            if (cfg.bombs && me[5] == 0 && bombValue[cur] >= cfg.bombMin && bombValue[cur] >= paintHere) {
                command = bombCommand(cur);
                spend(cur);
            } else if (val[cur] > 0 || paintHere > 0 || ampSpot == null) {
                command = "PAINT";
                val[cur] = 0;
            } else {
                command = "WAIT"; // amplifier spot: wait for the ally's bomb
            }
        } else if (target >= 0) {
            command = "MOVE " + DIRS[first[target]];
            destination = step(cur, first[target]);
            val[target] = 0;
        } else {
            command = "WAIT";
        }
        if (cfg.dodge && danger[destination]) {
            String safe = safeMove(r, cur, dist, first, weight);
            if (safe != null) {
                command = safe;
                destination = step(cur, Arrays.asList(DIRS).indexOf(safe.substring(5)));
            }
        }
        reserved[destination] = true;
        return command;
    }

    /**
     * Amplifier variant. V2: relay a team bomb arriving this turn when a new lane beats letting it roll on.
     * Then, if a team bomb will roll through this square within 2 turns, stay (bomb, paint or wait) so that it
     * gets charged. Null when nothing applies.
     */
    String ampDecision(int r, int cur) {
        if (!cfg.amp) {
            return null;
        }
        int[] me = robots[r];
        boolean stay = false;
        boolean arrivesNow = false;
        for (int[] b : bombs) {
            if (b[1] > 1 || b[3] * width + b[2] == cur) {
                continue;
            }
            List<Integer> path = new ArrayList<>();
            int[] sim = simulate(b, 2 * Rules.BOMB_SPEED, path, -1);
            int at = path.indexOf(cur);
            if (at < 0 || sim[0] == cur) {
                continue;
            }
            if (LabRules.MANUAL_RELAY && at < Rules.BOMB_SPEED && cfg.relay) {
                int[] end = simulate(b, 200, null, -1);
                double keep = 0;
                if (end[0] >= 0) {
                    for (int q : cone(end[0], b[4], end[1])) {
                        keep += baseValue(q);
                    }
                }
                int charge = Math.min(LabRules.MAX_CHARGE, b[6] + 1);
                double[] best = {-1e9, 0, 0};
                int bestD = -1;
                for (int d = 0; d < 4; d++) {
                    if (DX[d] == -DX[b[4]] && DY[d] == -DY[b[4]]) {
                        continue;
                    }
                    double[] lane = scanLane(cur, d, charge, r, -1, -1, -1);
                    if (lane[0] > best[0]) {
                        best = lane;
                        bestD = d;
                    }
                }
                if (bestD >= 0 && best[0] > keep + 1) {
                    reserved[cur] = true;
                    int p = cur;
                    for (int n = 0; n < (int) best[1]; n++) {
                        p += DX[bestD] + DY[bestD] * width;
                    }
                    for (int q : cone(p, bestD, (int) best[2])) {
                        val[q] = 0;
                    }
                    return "BOMB " + DIRS[bestD] + " " + (int) best[1];
                }
            }
            stay = true;
            arrivesNow |= at < Rules.BOMB_SPEED;
        }
        if (!stay || !cfg.ampStay) {
            return null;
        }
        reserved[cur] = true;
        boolean canBomb = me[5] == 0 && bombValue[cur] >= cfg.bombMin && !(LabRules.MANUAL_RELAY && arrivesNow);
        double paint = Math.max(val[cur], cfg.duo ? duoShare(r) : 0);
        if (canBomb && bombValue[cur] >= paint) {
            String cmd = bombCommand(cur);
            spend(cur);
            return cmd;
        }
        if (paint > 0 && !(LabRules.MANUAL_RELAY && arrivesNow)) {
            val[cur] = 0;
            return "PAINT";
        }
        return "WAIT";
    }

    /**
     * Deliberate amplifier: for each square s next to the lane of a ready teammate, the gain of that teammate's
     * best bomb if this robot stood on s (charged lane) over its best bomb now.
     */
    double[] ampSpots(int r, int cur, int[] dist) {
        double[] spot = new double[cells];
        for (int i = 0; i < robots.length; i++) {
            int[] o = robots[i];
            if (i == r || o[1] > 1 || o[4] > 0 || o[5] > 2) {
                continue;
            }
            int a = o[3] * width + o[2];
            double base = 0;
            for (int d = 0; d < 4; d++) {
                base = Math.max(base, scanLane(a, d, 0, i, -1, r, r)[0]);
            }
            for (int d = 0; d < 4; d++) {
                int s = a;
                for (int n = 1; n <= 3; n++) {
                    int nx = s % width + DX[d], ny = s / width + DY[d];
                    if (!inside(nx, ny) || wall[ny * width + nx]) {
                        break;
                    }
                    s = ny * width + nx;
                    if (occupant[s] >= 0 && occupant[s] != r) {
                        break;
                    }
                    if (dist[s] < 0 || dist[s] > o[5] + 3 || danger[s]) {
                        continue;
                    }
                    double gain = scanLane(a, d, 0, i, s, r, r)[0] - base;
                    spot[s] = Math.max(spot[s], gain);
                }
            }
        }
        return spot;
    }

    /** Moves next to a stunned teammate (stun 2) within 3 steps, or null. */
    String wakeMove(int r, int cur) {
        int[] dist = new int[cells], first = new int[cells];
        bfs(cur, true, dist, first);
        for (int i = 0; i < robots.length; i++) {
            int[] o = robots[i];
            if (i == r || o[1] > 1 || o[4] < 2) {
                continue;
            }
            int oc = o[3] * width + o[2];
            if (Math.abs(o[2] - robots[r][2]) + Math.abs(o[3] - robots[r][3]) == 1) {
                return null; // already adjacent: it wakes up while I work
            }
            for (int d = 0; d < 4; d++) {
                int nx = o[2] + DX[d], ny = o[3] + DY[d];
                if (!inside(nx, ny) || wall[ny * width + nx]) {
                    continue;
                }
                int n = ny * width + nx;
                if (dist[n] == 1 && !danger[n]) {
                    reserved[n] = true;
                    return "MOVE " + DIRS[first[n]];
                }
            }
        }
        return null;
    }

    int step(int c, int d) {
        int n = (c / width + DY[d]) * width + c % width + DX[d];
        return portalExit[n] >= 0 ? portalExit[n] : n;
    }

    int firstRobotOnPath(int[] bomb) {
        List<Integer> path = bombPath(bomb, Rules.BOMB_SPEED);
        return path.isEmpty() ? -1 : occupant[path.get(path.size() - 1)];
    }

    String safeMove(int r, int cur, int[] dist, int[] first, double[] weight) {
        String best = null;
        double bestValue = -1;
        for (int d = 0; d < 4; d++) {
            int nx = cur % width + DX[d], ny = cur / width + DY[d];
            if (!inside(nx, ny) || wall[ny * width + nx]) {
                continue;
            }
            int n = ny * width + nx;
            int dest = portalExit[n] >= 0 ? portalExit[n] : n;
            if (occupant[n] >= 0 || reserved[n] || danger[dest]) {
                continue;
            }
            double value = val[dest] * weight[dest] + 0.01;
            if (value > bestValue) {
                bestValue = value;
                best = "MOVE " + DIRS[d];
            }
        }
        return best;
    }

    double duoShare(int r) {
        int[] me = robots[r];
        int cur = me[3] * width + me[2];
        double best = 0;
        for (int i = 0; i < robots.length; i++) {
            int[] o = robots[i];
            if (o[1] != 1 || o[4] > 0) {
                continue;
            }
            for (int d = 0; d < 4; d++) {
                if (o[2] != me[2] + DX[d] || o[3] != me[3] + DY[d]) {
                    continue;
                }
                double total = val[cur] + val[o[3] * width + o[2]];
                int bx = me[2] - DX[d], by = me[3] - DY[d];
                if (inside(bx, by) && !wall[by * width + bx]) {
                    total += val[by * width + bx];
                }
                int fx = o[2] + DX[d], fy = o[3] + DY[d];
                if (inside(fx, fy) && !wall[fy * width + fx]) {
                    total += val[fy * width + fx];
                }
                best = Math.max(best, total / 2);
            }
        }
        return best;
    }
}
