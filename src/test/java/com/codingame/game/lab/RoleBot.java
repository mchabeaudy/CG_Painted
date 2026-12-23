package com.codingame.game.lab;

import static com.codingame.game.lab.View.BOMB_CD;
import static com.codingame.game.lab.View.DASH_CD;
import static com.codingame.game.lab.View.DIRS;
import static com.codingame.game.lab.View.DX;
import static com.codingame.game.lab.View.DY;
import static com.codingame.game.lab.View.OWNER;
import static com.codingame.game.lab.View.STUN;
import static com.codingame.game.lab.View.SWAP_CD;

import com.codingame.game.model.Rules;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Role-aware lab bot (born in experiment 4, see docs/lab/README.md): plays the painter or the attacker seat, as
 * the initial input says.
 *
 * <ul>
 * <li>Painter "strong": depth-5 lookahead on new / enemy squares with a potential field leaf, avoiding
 * bomb paths and squares that a ready enemy shooter or dasher covers, with a little random jitter (two
 * mirrored painters wanting the same square would otherwise stay stuck). "weak": greedy, one step.</li>
 * <li>Attacker styles: boss (bombs from spots, tackles enemy painters, swaps to rescue / relocate its
 * painter), hunter (chases the enemy painter), terr (territory bomber), guard (stays around its painter),
 * weak (boss with 50% random moves), idle (never acts). Mods: nodash, noswap, nobomb, nofuse (bombs roll
 * until they hit a wall or a robot).</li>
 * </ul>
 *
 * BOMB and SWAP are only used from league 2.
 */
final class RoleBot implements LabBot {

    static final int MAX_LANE = 14;
    static final double PDASH_MARGIN = 1.0;

    final String painterType;
    final String style;
    final Set<String> mods;
    final int level;
    final Random random;
    final View v = new View();

    double wBomb = 1, wHunt = 0.6, wGuard = 0.3, bombMin = 2.5, hitScale = 1, dashMin = 4;

    // state of the current turn
    int width, height, cells;
    boolean[] wall;
    int[] occupant;
    int[][] robots, bombs;
    double[] val, pot, risk;
    boolean[] danger, reserved, seen;
    double[] bombValue;
    int[] bombDir, bombFuse;

    RoleBot(String painterType, String style, Set<String> mods, int level, long seed) {
        this.painterType = painterType;
        this.style = style;
        this.mods = mods;
        this.level = level;
        this.random = new Random(seed);
        switch (style) {
            case "hunter":
                wBomb = 0.4; wHunt = 1.6; wGuard = 0; bombMin = 3.5; hitScale = 1.6; dashMin = 2;
                break;
            case "terr":
                wBomb = 1.4; wHunt = 0.15; wGuard = 0; bombMin = 1.5; hitScale = 0.3; dashMin = 6;
                break;
            case "guard":
                wBomb = 0.5; wHunt = 0.25; wGuard = 1.6; bombMin = 2.5; hitScale = 1; dashMin = 3;
                break;
            default:
        }
    }

    @Override
    public void init(List<String> lines) {
        v.init(lines);
        width = v.width;
        height = v.height;
        cells = v.cells;
    }

    @Override
    public List<String> turn(List<String> lines) {
        swapTargets.clear();
        v.parse(lines);
        wall = v.wall;
        occupant = v.occupant;
        robots = v.robots;
        bombs = v.bombs;
        pot = null;
        risk = null;
        val = new double[cells];
        for (int c = 0; c < cells; c++) {
            val[c] = wall[c] || v.owner[c] == '0' ? 0 : v.owner[c] == '1' ? 2 : 1;
        }
        danger = new boolean[cells];
        reserved = new boolean[cells];
        for (int[] b : bombs) {
            bombPath(b, Rules.BOMB_SPEED).forEach(c -> danger[c] = true);
            if (b[OWNER] <= 1) {
                claim(b);
            }
        }
        List<String> out = new ArrayList<>();
        for (int i = 0; i < robots.length; i++) {
            if (robots[i][OWNER] == 0) {
                out.add(v.myRole == 0 ? painter(i) : attacker(i));
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ helpers

    int cellOf(int[] o) {
        return o[View.Y] * width + o[View.X];
    }

    int manhattan(int a, int b) {
        return Math.abs(a % width - b % width) + Math.abs(a / width - b / width);
    }

    boolean inside(int x, int y) {
        return v.inside(x, y);
    }

    /** Square reached by a step (portals included). */
    int step(int c, int d) {
        int n = (c / width + DY[d]) * width + c % width + DX[d];
        return v.portalExit[n] >= 0 ? v.portalExit[n] : n;
    }

    /** Squares a bomb enters during the next steps (it stops at walls, robots and when its fuse runs out). */
    List<Integer> bombPath(int[] b, int steps) {
        List<Integer> path = new ArrayList<>();
        int cur = cellOf(b);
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

    /** Marks the cone of a friendly bomb in flight as already mine. */
    void claim(int[] bomb) {
        List<Integer> path = bombPath(bomb, 200);
        int end = path.isEmpty() ? cellOf(bomb) : path.get(path.size() - 1);
        for (int c : cone(end, bomb[4])) {
            val[c] = 0;
        }
    }

    List<Integer> cone(int p, int d) {
        List<Integer> list = new ArrayList<>(4);
        int x = p % width, y = p / width;
        int bx = x - DX[d], by = y - DY[d];
        addFree(list, x, y);
        addFree(list, bx, by);
        addFree(list, bx + DY[d], by + DX[d]);
        addFree(list, bx - DY[d], by - DX[d]);
        return list;
    }

    private void addFree(List<Integer> list, int x, int y) {
        if (v.free(x, y)) {
            list.add(y * width + x);
        }
    }

    /** Breadth-first search with portals; first[c] is the direction of the first step towards c. */
    void bfs(int start, int[] dist, int[] first) {
        Arrays.fill(dist, -1);
        Arrays.fill(first, -1);
        int[] queue = new int[cells];
        int head = 0, tail = 0;
        queue[tail++] = start;
        dist[start] = 0;
        while (head < tail) {
            int c = queue[head++];
            for (int d = 0; d < 4; d++) {
                int nx = c % width + DX[d], ny = c / width + DY[d];
                if (!inside(nx, ny) || wall[ny * width + nx]) {
                    continue;
                }
                int n = ny * width + nx;
                if (c == start && (occupant[n] >= 0 || reserved[n])) {
                    continue;
                }
                n = v.portalExit[n] >= 0 ? v.portalExit[n] : n;
                if (dist[n] >= 0) {
                    continue;
                }
                dist[n] = dist[c] + 1;
                first[n] = c == start ? d : first[c];
                queue[tail++] = n;
            }
        }
    }

    /** Best move that ends on a square no bomb reaches this turn, or null. */
    String safeMove(int cur) {
        String best = null;
        double bestValue = -1;
        for (int d = 0; d < 4; d++) {
            int nx = cur % width + DX[d], ny = cur / width + DY[d];
            if (!inside(nx, ny) || wall[ny * width + nx]) {
                continue;
            }
            int n = ny * width + nx;
            int dest = step(cur, d);
            if (occupant[n] >= 0 || reserved[n] || danger[dest]) {
                continue;
            }
            if (val[dest] + 0.01 > bestValue) {
                bestValue = val[dest] + 0.01;
                best = "MOVE " + DIRS[d];
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ painter

    void ensureRisk() {
        risk = new double[cells];
        for (int c = 0; c < cells; c++) {
            if (danger[c]) {
                risk[c] = 50;
            }
        }
        for (int[] b : bombs) {
            if (b[OWNER] >= 2) {
                risk[cellOf(b)] = 50;
            }
        }
        for (int[] o : robots) {
            if (o[OWNER] < 2 || o[STUN] > 0 || v.isPainter(o)) {
                continue;
            }
            for (int d = 0; d < 4; d++) {
                int p = cellOf(o);
                for (int n = 1; n <= Rules.DASH_RANGE; n++) {
                    int nx = p % width + DX[d], ny = p / width + DY[d];
                    if (!inside(nx, ny) || wall[ny * width + nx]) {
                        break;
                    }
                    p = ny * width + nx;
                    if (o[BOMB_CD] <= 1 && level >= 2) {
                        risk[p] += 1.2;
                    }
                    if (o[DASH_CD] == 0) {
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
            boolean changed = false;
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
                        changed = true;
                    }
                }
            }
            if (!changed) {
                break;
            }
        }
    }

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
            double value = disc * ((seen[n] ? 0 : val[n]) - 0.5 * risk[n]);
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
            if (o[OWNER] >= 2 && o[STUN] == 0 && manhattan(cellOf(o), n) == 1) {
                return true;
            }
        }
        return false;
    }

    String painter(int r) {
        int cur = cellOf(robots[r]);
        if (robots[r][STUN] > 0) {
            reserved[cur] = true;
            return "WAIT";
        }
        return painterType.equals("weak") ? weakPainter(cur) : strongPainter(cur, robots[r][DASH_CD] == 0 && level >= 2
                && !mods.contains("nopdash"));
    }

    String weakPainter(int cur) {
        List<Integer> free = new ArrayList<>();
        double bestValue = 0;
        int best = -1;
        for (int d = 0; d < 4; d++) {
            int nx = cur % width + DX[d], ny = cur / width + DY[d];
            if (!inside(nx, ny) || wall[ny * width + nx] || occupant[ny * width + nx] >= 0
                    || reserved[ny * width + nx]) {
                continue;
            }
            free.add(d);
            if (val[step(cur, d)] > bestValue) {
                bestValue = val[step(cur, d)];
                best = d;
            }
        }
        if (best < 0 && !free.isEmpty()) {
            best = free.get(random.nextInt(free.size()));
        }
        if (best < 0) {
            return "WAIT";
        }
        reserved[step(cur, best)] = true;
        val[step(cur, best)] = 0;
        return "MOVE " + DIRS[best];
    }

    String strongPainter(int cur, boolean canDash) {
        ensureRisk();
        for (int[] o : robots) {
            val[cellOf(o)] = 0; // cannot be painted while a robot stands there
        }
        computePot();
        seen = new boolean[cells];
        seen[cur] = true;
        double bestValue = -0.5 * risk[cur] + 0.9 * (0.5 * pot[cur]) * 0.9; // staying: no gain
        int bestD = -1;
        for (int d = 0; d < 4; d++) {
            int nx = cur % width + DX[d], ny = cur / width + DY[d];
            if (!inside(nx, ny) || wall[ny * width + nx]) {
                continue;
            }
            int n0 = ny * width + nx;
            int n = step(cur, d);
            if (occupant[n0] >= 0 || reserved[n0] || n != n0 && occupant[n] >= 0) {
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
        if (canDash) {
            int dashD = -1, dashEnd = -1;
            double dashValue = bestValue + PDASH_MARGIN;
            for (int d = 0; d < 4; d++) {
                int p = cur, len = 0;
                double gain = 0;
                List<Integer> path = new ArrayList<>();
                while (len < Rules.PAINTER_DASH_RANGE) {
                    int nx = p % width + DX[d], ny = p / width + DY[d];
                    boolean jumps = len == 0 && inside(nx, ny) && wall[ny * width + nx] && !mods.contains("nojump");
                    if (!jumps && (!inside(nx, ny) || wall[ny * width + nx] || occupant[ny * width + nx] >= 0
                            || reserved[ny * width + nx])) {
                        break;
                    }
                    p = ny * width + nx;
                    path.add(p);
                    gain += val[p];
                    len++;
                }
                if (len < 2) {
                    continue;
                }
                path.forEach(c -> seen[c] = true);
                double value = gain - risk[p] + 0.9 * search(p, 4, 0.9) + 0.35 * random.nextDouble();
                path.forEach(c -> seen[c] = false);
                seen[cur] = true;
                if (value > dashValue) {
                    dashValue = value;
                    dashD = d;
                    dashEnd = len;
                }
            }
            if (dashD >= 0) {
                int p = cur;
                for (int i = 0; i < dashEnd; i++) {
                    p += DY[dashD] * width + DX[dashD];
                    val[p] = 0;
                    reserved[p] = true;
                }
                return "DASH " + DIRS[dashD];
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

    boolean enabled(String action) {
        return !mods.contains("no" + action) && (level >= 2 || action.equals("dash"));
    }

    double hitBonus(int[] o, int n) {
        double base = v.isPainter(o) ? (o[STUN] == 0 ? 5.0 : 1.0) : (o[STUN] == 0 ? 2.0 : 0.5);
        return hitScale * base * (n <= 2 ? 1 : 0.6);
    }

    /** Best bomb launched from every square: value of the cone (and of a robot hit), direction and fuse. */
    void computeBombValues(int self) {
        bombValue = new double[cells];
        bombDir = new int[cells];
        bombFuse = new int[cells];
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
                        value = o[OWNER] <= 1 ? -8 : hitBonus(o, n);
                    }
                    for (int q : cone(p, d)) {
                        value += val[q];
                    }
                    int ax = p % width + DX[d], ay = p / width + DY[d];
                    boolean end = stop || !inside(ax, ay) || wall[ay * width + ax] || n == MAX_LANE;
                    if (value > bombValue[c] && (end || !mods.contains("nofuse"))) {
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

    String bombCommand(int c) {
        return "BOMB " + DIRS[bombDir[c]] + (mods.contains("nofuse") ? "" : " " + bombFuse[c]);
    }

    /** Reserves the cone of a planned bomb so that the next robot does not repeat it. */
    void spend(int c) {
        int p = c;
        for (int n = 0; n < bombFuse[c]; n++) {
            p += DX[bombDir[c]] + DY[bombDir[c]] * width;
        }
        for (int q : cone(p, bombDir[c])) {
            val[q] = 0;
        }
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

    /** Squares strictly between a and b when aligned with no wall between, else null. */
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

    String attacker(int r) {
        int[] me = robots[r];
        int cur = cellOf(me);
        reserved[cur] = true;
        if (me[STUN] > 0 || style.equals("idle")) {
            return "WAIT";
        }
        if (style.equals("weak") && random.nextDouble() < 0.5) {
            for (int tries = 0; tries < 4; tries++) {
                int d = random.nextInt(4);
                int nx = cur % width + DX[d], ny = cur / width + DY[d];
                int n = ny * width + nx;
                if (v.free(nx, ny) && occupant[n] < 0 && !reserved[n] && !danger[n]) {
                    reserved[n] = true;
                    return "MOVE " + DIRS[d];
                }
            }
        }
        computeBombValues(r);
        List<Integer> ownPainters = new ArrayList<>(), enemyPainters = new ArrayList<>(),
                enemyAttackers = new ArrayList<>();
        for (int i = 0; i < robots.length; i++) {
            if (i == r) {
                continue;
            }
            if (robots[i][OWNER] == 1) {
                ownPainters.add(i);
            } else if (robots[i][OWNER] >= 2) {
                (v.isPainter(robots[i]) ? enemyPainters : enemyAttackers).add(i);
            }
        }
        String kit = swap(me, cur, ownPainters);
        if (kit == null) {
            kit = dash(me, cur);
        }
        return kit != null ? kit : walkOrBomb(me, cur, ownPainters, enemyPainters, enemyAttackers);
    }

    /** Painters that my robots already swap this turn. */
    private final Set<Integer> swapTargets = new HashSet<>();

    /** SWAP with a stunned painter in a bomb's path (rescue), or with one in an empty area while mine is rich. */
    String swap(int[] me, int cur, List<Integer> ownPainters) {
        if (me[SWAP_CD] != 0 || !enabled("swap") || ownPainters.isEmpty()) {
            return null;
        }
        if (danger[cur]) {
            return null;
        }
        int best = -1;
        double bestNeed = 0;
        for (int i : ownPainters) {
            int painterCell = cellOf(robots[i]);
            double region = regionValue(painterCell), need = 0;
            if (danger[painterCell] && robots[i][STUN] > 0) {
                need = 100;
            } else if (manhattan(cur, painterCell) >= 4 && region <= 2 && regionValue(cur) >= 8) {
                need = 10 - region;
            }
            if (need > bestNeed && !swapTargets.contains(robots[i][View.ID])) {
                bestNeed = need;
                best = robots[i][View.ID];
            }
        }
        if (best < 0) {
            return null;
        }
        swapTargets.add(best);
        return "SWAP " + best;
    }

    /** DASH into an enemy robot in line within range (enemy painters first). */
    String dash(int[] me, int cur) {
        if (me[DASH_CD] != 0 || !enabled("dash")) {
            return null;
        }
        double bestValue = 0;
        int bestD = -1;
        for (int d = 0; d < 4; d++) {
            int p = cur;
            for (int n = 1; n <= Rules.DASH_RANGE; n++) {
                int nx = p % width + DX[d], ny = p / width + DY[d];
                if (!inside(nx, ny) || wall[ny * width + nx]) {
                    break;
                }
                p = ny * width + nx;
                if (occupant[p] >= 0) {
                    int[] o = robots[occupant[p]];
                    if (o[OWNER] >= 2) {
                        double value = v.isPainter(o) ? (o[STUN] == 0 ? 8 : 0) : (o[STUN] == 0 ? 2.5 : 0);
                        if (!v.isPainter(o) && style.equals("hunter")) {
                            value *= 1.4;
                        }
                        int landing = p - (DX[d] + DY[d] * width);
                        if (value > bestValue && !danger[landing]) {
                            bestValue = value;
                            bestD = d;
                        }
                    }
                    break;
                }
            }
        }
        return bestD >= 0 && bestValue >= dashMin ? "DASH " + DIRS[bestD] : null;
    }

    /** Walks towards the best spot (bomb spot, hunting or guarding position), bombs when standing on it. */
    String walkOrBomb(int[] me, int cur, List<Integer> ownPainters, List<Integer> enemyPainters,
            List<Integer> enemyAttackers) {
        boolean useBombs = enabled("bomb");
        int[] dist = new int[cells], first = new int[cells];
        bfs(cur, dist, first);
        int threat = threat(ownPainters, enemyPainters, enemyAttackers);
        int target = -1;
        double bestScore = 0;
        for (int c = 0; c < cells; c++) {
            if (dist[c] < 0 || wall[c]) {
                continue;
            }
            double gain = 0;
            if (useBombs && me[BOMB_CD] <= dist[c] && bombValue[c] >= bombMin
                    && (!style.equals("hunter") || dist[c] <= 3)) {
                gain += wBomb * bombValue[c];
            }
            for (int i : enemyPainters) {
                int[] o = robots[i];
                if (o[STUN] >= 2) {
                    continue;
                }
                int oc = cellOf(o);
                List<Integer> line = between(c, oc);
                boolean lineFree = line != null && !line.isEmpty() && line.size() <= 2;
                if (line != null) {
                    for (int q : line) {
                        lineFree &= occupant[q] < 0;
                    }
                }
                gain += wHunt * ((lineFree ? 5 : 0) + Math.max(0, 5 - manhattan(c, oc)) * 0.6);
            }
            for (int i : ownPainters) {
                int md = manhattan(c, cellOf(robots[i]));
                if (wGuard > 0 && md >= 1 && md <= 3) {
                    double gv = 5 - 1.5 * Math.abs(md - 1) - (threat >= 0 ? 0.15 * manhattan(c, threat) : 0);
                    gain += wGuard * Math.max(0, gv);
                }
            }
            double score = gain / (dist[c] + 1) - dist[c] * 1e-4;
            if (gain > 0 && score > bestScore) {
                bestScore = score;
                target = c;
            }
        }
        String command = "WAIT";
        int destination = cur;
        if (target == cur) {
            if (useBombs && me[BOMB_CD] == 0 && bombValue[cur] >= bombMin) {
                command = bombCommand(cur);
                spend(cur);
            }
        } else if (target >= 0) {
            command = "MOVE " + DIRS[first[target]];
            destination = step(cur, first[target]);
        }
        if (danger[destination]) {
            String safe = safeMove(cur);
            if (safe != null) {
                command = safe;
                destination = step(cur, Arrays.asList(DIRS).indexOf(safe.substring(5)));
            }
        }
        reserved[destination] = true;
        return command;
    }

    /** The enemy attacker closest to my painter (or the closest enemy painter), -1 if none. */
    int threat(List<Integer> ownPainters, List<Integer> enemyPainters, List<Integer> enemyAttackers) {
        if (ownPainters.isEmpty()) {
            return -1;
        }
        int painter = cellOf(robots[ownPainters.get(0)]);
        int threat = -1, best = 99;
        for (int i : enemyAttackers) {
            int d = manhattan(cellOf(robots[i]), painter);
            if (robots[i][STUN] == 0 && d < best) {
                best = d;
                threat = cellOf(robots[i]);
            }
        }
        if (threat < 0) {
            for (int i : enemyPainters) {
                int d = manhattan(cellOf(robots[i]), painter);
                if (d < best) {
                    best = d;
                    threat = cellOf(robots[i]);
                }
            }
        }
        return threat;
    }
}
