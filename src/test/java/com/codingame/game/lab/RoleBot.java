package com.codingame.game.lab;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Role-aware bot of the roles variant (exp4): plays the painter or the attacker seat, depending on the "ROLE r" line
 * the lab appends to the initial input (0 painter, 1 attacker). Painter: greedy lookahead on new/enemy squares,
 * avoiding bomb paths and ready shooters/dashers. Attacker styles: boss, hunter, terr (territory bomber), guard
 * (bodyguard), weak (boss with 50% random moves), idle. Mods (set): nodash, nobarrier, noswap, nobomb.
 */
final class RoleBot extends ParamBot {

    static final int[] REL_TO_ABS = {0, 2, 1, 3};

    final String painterType;
    final String style;
    final Set<String> mods;
    int role;
    double[] pot, risk;
    double wBomb, wHunt, wGuard, wWake, bombMin, hitScale, dashMin;
    /** Crates variant: weights of shielding the painter lane, denying the enemy painter, breaking crates around the own painter. */
    double wShield = 1, wDeny = 1, wBreak = 1;
    double[] breakVal;

    RoleBot(Config cfg, String painterType, String style, Set<String> mods) {
        super(cfg);
        this.painterType = painterType;
        this.style = style;
        this.mods = mods;
        wBomb = 1;
        wHunt = 0.6;
        wGuard = 0.3;
        wWake = 1;
        bombMin = 2.5;
        hitScale = 1;
        dashMin = 4;
        switch (style) {
            case "hunter":
                wBomb = 0.4; wHunt = 1.6; wGuard = 0; wWake = 0.3; bombMin = 3.5; hitScale = 1.6; dashMin = 2;
                wShield = 0.6; wDeny = 1.5; wBreak = 0.7;
                break;
            case "terr":
                wBomb = 1.4; wHunt = 0.15; wGuard = 0; wWake = 0.5; bombMin = 1.5; hitScale = 0.3; dashMin = 6;
                wShield = 0.3; wDeny = 0.4; wBreak = 0.5;
                break;
            case "guard":
                wBomb = 0.5; wHunt = 0.25; wGuard = 1.6; wWake = 1.3; bombMin = 2.5; hitScale = 1; dashMin = 3;
                wShield = 2.0; wDeny = 1.0; wBreak = 1.5;
                break;
            default:
        }
    }

    @Override
    public void init(List<String> lines) {
        super.init(lines);
        int portals = Integer.parseInt(lines.get(3).trim());
        role = Integer.parseInt(lines.get(4 + portals).trim().split("\\s+")[1]);
    }

    @Override
    public List<String> turn(List<String> lines) {
        pot = null;
        risk = null;
        breakVal = null;
        return super.turn(lines);
    }

    boolean isPainter(int[] o) {
        return (v.myId ^ REL_TO_ABS[o[1]]) < 2;
    }

    @Override
    String decide(int r, int[][] teamDist) {
        return role == 0 ? painter(r) : attacker(r);
    }

    // ------------------------------------------------------------------ painter

    void ensureRisk() {
        if (risk != null) {
            return;
        }
        risk = new double[cells];
        for (int c = 0; c < cells; c++) {
            if (danger[c]) {
                risk[c] = 50;
            }
        }
        for (int[] b : bombs) {
            if (b[1] >= 2) {
                risk[b[3] * width + b[2]] = 50;
            }
        }
        for (int[] o : robots) {
            if (o[1] < 2 || o[4] > 0 || isPainter(o)) {
                continue;
            }
            int oc = o[3] * width + o[2];
            for (int d = 0; d < 4; d++) {
                int p = oc;
                for (int n = 1; n <= 4; n++) {
                    int nx = p % width + DX[d], ny = p / width + DY[d];
                    if (!inside(nx, ny) || wall[ny * width + nx]) {
                        break;
                    }
                    p = ny * width + nx;
                    if (o[5] <= 1) {
                        risk[p] += 1.2;
                    }
                    if (o.length > 6 && o[6] == 0 && LabRules.ROLE_OPTS.dash) {
                        risk[p] += 2.0;
                    }
                    if (occupant[p] >= 0) {
                        break;
                    }
                }
            }
        }
    }

    void computePot() {
        pot = new double[cells];
        for (int c = 0; c < cells; c++) {
            pot[c] = wall[c] ? 0 : val[c];
        }
        for (int pass = 0; pass < width + height; pass++) {
            boolean ch = false;
            for (int c = 0; c < cells; c++) {
                if (wall[c]) {
                    continue;
                }
                for (int d = 0; d < 4; d++) {
                    int nx = c % width + DX[d], ny = c / width + DY[d];
                    if (!inside(nx, ny) || wall[ny * width + nx]) {
                        continue;
                    }
                    double x = 0.8 * pot[ny * width + nx];
                    if (x > pot[c] + 1e-9) {
                        pot[c] = x;
                        ch = true;
                    }
                }
            }
            if (!ch) {
                break;
            }
        }
    }

    boolean[] seen;

    double search(int c, int depth, double disc) {
        if (depth == 0) {
            return disc * 0.5 * pot[c];
        }
        double best = -1e9;
        for (int d = 0; d < 4; d++) {
            int nx = c % width + DX[d], ny = c / width + DY[d];
            if (!inside(nx, ny) || wall[ny * width + nx]) {
                continue;
            }
            int n = step(c, d);
            double gain = seen[n] ? 0 : val[n];
            double value = disc * (gain - 0.5 * risk[n]);
            boolean was = seen[n];
            seen[n] = true;
            value += search(n, depth - 1, disc * 0.9);
            seen[n] = was;
            best = Math.max(best, value);
        }
        return best;
    }

    /** An unstunned enemy robot is next to the square: it may want it too (both would stay put). */
    boolean contested(int n) {
        for (int[] o : robots) {
            if (o[1] >= 2 && o[4] == 0 && manhattan(cellOf(o), n) == 1) {
                return true;
            }
        }
        return false;
    }

    String painter(int r) {
        int[] me = robots[r];
        int cur = me[3] * width + me[2];
        if (me[4] > 0) {
            reserved[cur] = true;
            return "WAIT";
        }
        if (painterType.equals("weak")) {
            List<Integer> ds = new ArrayList<>();
            double bv = 0;
            int best = -1;
            for (int d = 0; d < 4; d++) {
                int nx = cur % width + DX[d], ny = cur / width + DY[d];
                if (!inside(nx, ny) || wall[ny * width + nx]) {
                    continue;
                }
                int n = ny * width + nx;
                if (occupant[n] >= 0 || reserved[n]) {
                    continue;
                }
                ds.add(d);
                if (val[step(cur, d)] > bv) {
                    bv = val[step(cur, d)];
                    best = d;
                }
            }
            if (best < 0 && !ds.isEmpty()) {
                best = ds.get(random.nextInt(ds.size()));
            }
            if (best < 0) {
                return "WAIT";
            }
            reserved[step(cur, best)] = true;
            val[step(cur, best)] = 0;
            return "MOVE " + DIRS[best];
        }
        ensureRisk();
        for (int[] o : robots) {
            val[cellOf(o)] = 0; // cannot be painted while a robot stands there
        }
        computePot();
        seen = new boolean[cells];
        seen[cur] = true;
        double bestValue = 0.0 - 0.5 * risk[cur]; // staying: no gain, own square
        bestValue += 0.9 * (0.5 * pot[cur]) * 0.9;
        int bestD = -1;
        for (int d = 0; d < 4; d++) {
            int nx = cur % width + DX[d], ny = cur / width + DY[d];
            if (!inside(nx, ny) || wall[ny * width + nx]) {
                continue;
            }
            int n0 = ny * width + nx;
            if (occupant[n0] >= 0 || reserved[n0]) {
                continue;
            }
            int n = step(cur, d);
            if (n != n0 && occupant[n] >= 0) {
                continue;
            }
            seen[n] = true;
            double value = val[n] - risk[n] + 0.9 * search(n, 4, 0.9);
            seen[n] = false;
            value += 0.35 * random.nextDouble() - (contested(n) ? 0.3 : 0);
            if (value > bestValue) {
                bestValue = value;
                bestD = d;
            }
        }
        if (bestD < 0) {
            return "WAIT";
        }
        int n = step(cur, bestD);
        val[n] = 0;
        reserved[n] = true;
        return "MOVE " + DIRS[bestD];
    }

    // ------------------------------------------------------------------ attacker

    int cellOf(int[] o) {
        return o[3] * width + o[2];
    }

    int manhattan(int a, int b) {
        return Math.abs(a % width - b % width) + Math.abs(a / width - b / width);
    }

    double hitBonus(int[] o, int n) {
        double base;
        if (isPainter(o)) {
            base = o[4] == 0 ? (LabRules.ROLES.equals("pb") ? 3.5 : 5.0) : 1.0;
        } else {
            base = o[4] == 0 ? 2.0 : 0.5;
        }
        return hitScale * base * (n <= 2 ? 1 : 0.6);
    }

    void computeAttackBombs(int self) {
        bombValue = new double[cells];
        bombDir = new int[cells];
        bombFuse = new int[cells];
        bombCharge = null;
        Arrays.fill(bombValue, -1e9);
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
                    double value = 0;
                    boolean stop = false;
                    if (occupant[p] >= 0 && occupant[p] != self) {
                        int[] o = robots[occupant[p]];
                        stop = true;
                        value = o[1] <= 1 ? -8 : hitBonus(o, n);
                    }
                    for (int q : cone(p, d)) {
                        value += val[q];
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

    boolean enabled(String kit) {
        return !mods.contains("no" + kit);
    }

    double regionValue(int c) {
        double sum = 0;
        for (int q = 0; q < cells; q++) {
            if (!wall[q] && manhattan(c, q) <= 3) {
                sum += val[q];
            }
        }
        return sum;
    }

    /** Squares strictly between a and b when aligned and no wall between, else null (robots ignored except listed). */
    List<Integer> between(int a, int b) {
        int ax = a % width, ay = a / width, bx = b % width, by = b / width;
        if (ax != bx && ay != by || a == b) {
            return null;
        }
        int dx = Integer.signum(bx - ax), dy = Integer.signum(by - ay);
        List<Integer> list = new ArrayList<>();
        int x = ax + dx, y = ay + dy;
        while (x != bx || y != by) {
            if (!inside(x, y) || wall[y * width + x]) {
                return null;
            }
            list.add(y * width + x);
            x += dx;
            y += dy;
        }
        return list;
    }

    // ------------------------------------------------------------------ crates (exp5)

    static final double DISC = Double.parseDouble(System.getProperty("crate.disc", "0.85"));
    static final double SCALE = Double.parseDouble(System.getProperty("crate.scale", "3"));

    /** Mod cplus: attackers value crates three times more (usage upper bound probe). */
    double mult() {
        return mods.contains("cplus") ? 3 : 1;
    }

    boolean crateOn() {
        return LabRules.CRATES > 0 && !mods.contains("nocrate");
    }

    /** Discounted value of the squares reachable on foot from a square (walls given, robots ignored). */
    double reach(int from, boolean[] w) {
        int[] dist = new int[cells];
        Arrays.fill(dist, -1);
        int[] queue = new int[cells];
        int qh = 0, qt = 0;
        queue[qt++] = from;
        dist[from] = 0;
        double sum = 0;
        while (qh < qt) {
            int c = queue[qh++];
            sum += val[c] * Math.pow(DISC, dist[c]);
            for (int d = 0; d < 4; d++) {
                int nx = c % width + DX[d], ny = c / width + DY[d];
                if (!inside(nx, ny) || w[ny * width + nx]) {
                    continue;
                }
                int n = ny * width + nx;
                if (dist[n] < 0) {
                    dist[n] = dist[c] + 1;
                    queue[qt++] = n;
                }
            }
        }
        return sum;
    }

    List<Integer> painterCells(boolean own) {
        List<Integer> list = new ArrayList<>();
        for (int[] o : robots) {
            if (isPainter(o) && (o[1] <= 1) == own) {
                list.add(cellOf(o));
            }
        }
        return list;
    }

    /** Per crate square: value of opening it for the own painters (reach gained) minus the value for the enemy painters. */
    void computeBreakVals() {
        breakVal = new double[cells];
        List<Integer> own = painterCells(true), enemy = painterCells(false);
        for (int c = 0; c < cells; c++) {
            if (v.crateHp[c] <= 0) {
                continue;
            }
            boolean[] w = wall.clone();
            w[c] = false;
            double gainOwn = 0, gainEnemy = 0;
            for (int p : own) {
                gainOwn += reach(p, w) - reach(p, wall);
            }
            for (int p : enemy) {
                gainEnemy += reach(p, w) - reach(p, wall);
            }
            breakVal[c] = SCALE * mult() * (gainOwn - 0.5 * gainEnemy);
            if (Boolean.getBoolean("crate.debug")) { System.err.println("DBG t" + v.turn + " crate " + c % width + "," + c / width + " own " + gainOwn + " en " + gainEnemy); }
        }
    }

    boolean bombAt(int c) {
        for (int[] b : bombs) {
            if (b[3] * width + b[2] == c) {
                return true;
            }
        }
        return false;
    }

    /** HIT / push decision of an attacker next to a crate, null when nothing is worth the turn. */
    String crateAction(int cur, List<Integer> ownPainters, List<Integer> enemyPainters, List<Integer> enemyAtt) {
        if (breakVal == null) {
            computeBreakVals();
        }
        double best = mods.contains("cplus") ? 0.8 : 1.5;
        String cmd = null;
        for (int d = 0; d < 4; d++) {
            int nx = cur % width + DX[d], ny = cur / width + DY[d];
            if (!inside(nx, ny)) {
                continue;
            }
            int c = ny * width + nx;
            if (v.crateHp[c] <= 0) {
                continue;
            }
            // break it
            double hv = wBreak * breakVal[c] / v.crateHp[c];
            if (hv > best) {
                best = hv;
                cmd = "HIT " + DIRS[d];
            }
            // push it
            int bx = nx + DX[d], by = ny + DY[d];
            if (!inside(bx, by) || wall[by * width + bx] || occupant[by * width + bx] >= 0
                    || portalExit[by * width + bx] >= 0 || bombAt(by * width + bx) || reserved[by * width + bx]) {
                continue;
            }
            int behind = by * width + bx;
            double shield = 0;
            for (int pi : ownPainters) {
                int pc = cellOf(robots[pi]);
                for (int ei : enemyAtt) {
                    int[] e = robots[ei];
                    if (e[4] > 0 || e[5] > 1) {
                        continue;
                    }
                    List<Integer> bt = between(cellOf(e), pc);
                    if (bt != null && bt.contains(behind) && bt.size() <= 8) {
                        shield = 6;
                    }
                }
                for (int[] b : bombs) {
                    if (b[1] >= 2) {
                        List<Integer> path = bombPath(b, 8);
                        int at = path.indexOf(pc);
                        if (at >= 0 && path.indexOf(behind) >= 0 && path.indexOf(behind) < at) {
                            shield = 6;
                        }
                    }
                }
            }
            boolean[] w2 = wall.clone();
            w2[c] = false;
            w2[behind] = true;
            double lossE = 0, lossO = 0;
            for (int p : painterCells(false)) {
                lossE += reach(p, wall) - reach(p, w2);
            }
            for (int p : painterCells(true)) {
                lossO += reach(p, wall) - reach(p, w2);
            }
            double pv = wShield * shield + wDeny * SCALE * mult() * (lossE - 2 * lossO);
            if (pv > best) {
                best = pv;
                cmd = "MOVE " + DIRS[d];
            }
        }
        return cmd;
    }

    String attacker(int r) {
        int[] me = robots[r];
        int cur = me[3] * width + me[2];
        if (me[4] > 0) {
            reserved[cur] = true;
            return "WAIT";
        }
        if (style.equals("idle")) {
            reserved[cur] = true;
            return "WAIT";
        }
        if (style.equals("weak") && random.nextDouble() < 0.5) {
            for (int tries = 0; tries < 4; tries++) {
                int d = random.nextInt(4);
                int nx = cur % width + DX[d], ny = cur / width + DY[d];
                if (inside(nx, ny) && !wall[ny * width + nx] && occupant[ny * width + nx] < 0 && !reserved[ny * width + nx]
                        && !danger[ny * width + nx]) {
                    reserved[ny * width + nx] = true;
                    return "MOVE " + DIRS[d];
                }
            }
        }
        int kitDash = me.length > 6 ? me[6] : 9, kitBarrier = me.length > 7 ? me[7] : 9, kitSwap = me.length > 8 ? me[8] : 9;
        boolean useBombs = !mods.contains("nobomb");
        computeAttackBombs(r);
        // allies and enemies
        List<Integer> ownPainters = new ArrayList<>(), enemyPainters = new ArrayList<>(), enemyAtt = new ArrayList<>();
        for (int i = 0; i < robots.length; i++) {
            if (i == r) {
                continue;
            }
            if (robots[i][1] == 1) {
                ownPainters.add(i);
            } else if (robots[i][1] >= 2) {
                (isPainter(robots[i]) ? enemyPainters : enemyAtt).add(i);
            }
        }
        // 1. swap
        if (kitSwap == 0 && enabled("swap") && LabRules.ROLE_OPTS.swap && !ownPainters.isEmpty()) {
            int best = -1, bd = 99;
            for (int i : ownPainters) {
                int d = manhattan(cur, cellOf(robots[i]));
                if (d < bd) {
                    bd = d;
                    best = i;
                }
            }
            int pc = cellOf(robots[best]);
            boolean rescue = danger[pc] && !danger[cur] && robots[best][4] > 0;
            boolean relocate = bd >= 4 && regionValue(pc) <= 2 && regionValue(cur) >= 8 && !danger[cur];
            if (rescue || relocate) {
                reserved[cur] = true;
                return "SWAP";
            }
        }
        // 2. dash tackle
        if (kitDash == 0 && enabled("dash") && LabRules.ROLE_OPTS.dash) {
            double bestV = 0;
            int bestD = -1;
            for (int d = 0; d < 4; d++) {
                int p = cur;
                for (int n = 1; n <= 4; n++) {
                    int nx = p % width + DX[d], ny = p / width + DY[d];
                    if (!inside(nx, ny) || wall[ny * width + nx]) {
                        break;
                    }
                    p = ny * width + nx;
                    if (occupant[p] >= 0) {
                        int[] o = robots[occupant[p]];
                        if (o[1] >= 2) {
                            double v = isPainter(o) ? (o[4] == 0 ? 8 : 0) : (o[4] == 0 ? 2.5 : 0);
                            if (!isPainter(o) && style.equals("hunter")) {
                                v *= 1.4;
                            }
                            int landing = p - (DX[d] + DY[d] * width);
                            if (v > bestV && !danger[landing]) {
                                bestV = v;
                                bestD = d;
                            }
                        }
                        break;
                    }
                    if (n == 4) {
                        break;
                    }
                }
            }
            if (bestD >= 0 && bestV >= dashMin) {
                reserved[cur] = true;
                return "DASH " + DIRS[bestD];
            }
        }
        // 2b. crates: push / hit
        if (crateOn()) {
            String cc = crateAction(cur, ownPainters, enemyPainters, enemyAtt);
            if (cc != null) {
                reserved[cur] = true;
                if (cc.startsWith("MOVE")) {
                    int d = Arrays.asList(DIRS).indexOf(cc.substring(5));
                    int c1 = step(cur, d);
                    reserved[c1] = true;
                    reserved[c1 + DX[d] + DY[d] * width] = true;
                }
                return cc;
            }
        }
        // 3. barrier in front of the painter's lane
        if (kitBarrier == 0 && enabled("barrier") && LabRules.ROLE_OPTS.barrier && !ownPainters.isEmpty()) {
            for (int pi : ownPainters) {
                int pc = cellOf(robots[pi]);
                for (int d = 0; d < 4; d++) {
                    int nx = cur % width + DX[d], ny = cur / width + DY[d];
                    if (!inside(nx, ny) || wall[ny * width + nx]) {
                        continue;
                    }
                    int s = ny * width + nx;
                    if (occupant[s] >= 0 || portalExit[s] >= 0) {
                        continue;
                    }
                    boolean block = false;
                    for (int ei : enemyAtt) {
                        int[] e = robots[ei];
                        if (e[4] > 0 || e[5] > 1) {
                            continue;
                        }
                        List<Integer> bt = between(cellOf(e), pc);
                        if (bt != null && bt.contains(s) && bt.size() <= 8) {
                            boolean clear = true;
                            for (int q : bt) {
                                if (occupant[q] >= 0 && q != cur) {
                                    clear = false;
                                }
                            }
                            block |= clear;
                        }
                    }
                    for (int[] b : bombs) {
                        if (b[1] >= 2) {
                            List<Integer> path = bombPath(b, 8);
                            int at = path.indexOf(pc);
                            if (at >= 0 && path.indexOf(s) >= 0 && path.indexOf(s) < at) {
                                block = true;
                            }
                        }
                    }
                    if (block) {
                        reserved[cur] = true;
                        return "BARRIER " + DIRS[d];
                    }
                }
            }
        }
        // 4. move / bomb / wait by the best spot
        int[] dist = new int[cells], first = new int[cells];
        bfs(cur, true, dist, first);
        double[] g = new double[cells];
        int[] ac = ownPainters.stream().mapToInt(i -> cellOf(robots[i])).toArray();
        int threat = -1;
        if (!ownPainters.isEmpty()) {
            int bd = 99;
            for (int ei : enemyAtt) {
                int d = manhattan(cellOf(robots[ei]), ac[0]);
                if (robots[ei][4] == 0 && d < bd) {
                    bd = d;
                    threat = cellOf(robots[ei]);
                }
            }
            if (threat < 0) { // no attacker threat: face the nearest enemy painter
                for (int ei : enemyPainters) {
                    int d = manhattan(cellOf(robots[ei]), ac[0]);
                    if (d < bd) {
                        bd = d;
                        threat = cellOf(robots[ei]);
                    }
                }
            }
        }
        for (int c = 0; c < cells; c++) {
            if (dist[c] < 0 || wall[c]) {
                continue;
            }
            double gain = 0;
            if (useBombs && me[5] <= dist[c] && bombValue[c] >= bombMin
                    && (!style.equals("hunter") || dist[c] <= 3)) {
                gain += wBomb * bombValue[c];
            }
            for (int pi : enemyPainters) {
                int[] o = robots[pi];
                if (o[4] >= 2) {
                    continue;
                }
                int oc = cellOf(o);
                int md = manhattan(c, oc);
                List<Integer> bt = between(c, oc);
                boolean lineFree = bt != null && bt.size() >= 1 && bt.size() <= 2;
                if (bt != null) {
                    for (int q : bt) {
                        lineFree &= occupant[q] < 0;
                    }
                }
                gain += wHunt * ((lineFree ? 5 : 0) + Math.max(0, 5 - md) * 0.6);
            }
            for (int pi : ownPainters) {
                int[] o = robots[pi];
                int oc = cellOf(o);
                int md = manhattan(c, oc);
                if (o[4] >= 2 && md == 1) {
                    gain += wWake * 4;
                }
                if (wGuard > 0 && md <= 3 && md >= 1) {
                    double gv = 5 - 1.5 * Math.abs(md - 1) - (threat >= 0 ? 0.15 * manhattan(c, threat) : 0);
                    gain += wGuard * Math.max(0, gv);
                }
            }
            if (LabRules.ATT_PAINT) {
                gain += val[c] * 0.8;
            }
            if (crateOn()) { // walk next to a crate that blocks the own painter
                if (breakVal == null) {
                    computeBreakVals();
                }
                for (int d = 0; d < 4; d++) {
                    int nx = c % width + DX[d], ny = c / width + DY[d];
                    if (inside(nx, ny) && v.crateHp[ny * width + nx] > 0 && c != cur) {
                        gain += wBreak * Math.min(5, Math.max(0, breakVal[ny * width + nx] - 2)) * 0.5;
                    }
                }
            }
            g[c] = gain;
        }
        int target = -1;
        double bestScore = 0;
        for (int c = 0; c < cells; c++) {
            if (g[c] <= 0) {
                continue;
            }
            double score = g[c] / (dist[c] + 1) - dist[c] * 1e-4;
            if (score > bestScore) {
                bestScore = score;
                target = c;
            }
        }
        String command = "WAIT";
        int destination = cur;
        if (target == cur) {
            if (useBombs && me[5] == 0 && bombValue[cur] >= bombMin) {
                command = bombCommand(cur);
                spend(cur);
            } else if (LabRules.ATT_PAINT && val[cur] > 0) {
                command = "PAINT";
                val[cur] = 0;
            }
        } else if (target >= 0) {
            command = "MOVE " + DIRS[first[target]];
            destination = step(cur, first[target]);
        }
        if (danger[destination]) {
            double[] w = new double[cells];
            Arrays.fill(w, 1);
            String safe = safeMove(r, cur, dist, first, w);
            if (safe != null) {
                command = safe;
                destination = step(cur, Arrays.asList(DIRS).indexOf(safe.substring(5)));
            }
        }
        reserved[destination] = true;
        return command;
    }
}
