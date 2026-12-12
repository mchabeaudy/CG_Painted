import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;

/**
 * Boss of league 2 (2 vs 2, one robot per player).
 *
 * Chooses the square with the best value per turn, counting the turns needed to walk there:
 * painting is worth 1 (2 on enemy paint), and so is a rolling bomb launched from there along a
 * corridor, with the fuse set so that its cone (4 squares) lands on unpainted or enemy squares.
 * It does not hit teammates, does not repeat a bomb already rolling for its team, does not
 * fight its ally for a square next to both of them, and steps out of the way of any bomb about to
 * reach it (bombs start rolling the turn after their launch).
 */
class Player {

    static final int LEVEL = 2;
    /** Rolling bombs (league 2+). */
    static final boolean BOMBS = LEVEL >= 2;
    /** Steps out of the way of a bomb that is about to reach the robot. */
    static final boolean DODGE = LEVEL >= 2;
    /** Spreads the robots of the whole team over the map and wakes stunned teammates up. */
    static final boolean TEAMWORK = LEVEL >= 3;
    /** Paints side by side with a teammate (duo paint) and relays teammate bombs. */
    static final boolean DUO = LEVEL >= 3;
    static final boolean RELAY = LEVEL >= 3;
    /** Value of a square: neutral 1, enemy paint 2 (it is a swing of 2 in the score difference). */
    static final double ENEMY_VALUE = 2;
    /** Only bombs from the square it stands on (never walks to a distant bomb spot). */
    static final boolean LOCAL_BOMB = LEVEL >= 2;
    /** A bomb is launched when its cone is worth at least this much (painting is worth 1 per turn). */
    static final double BOMB_MIN = 2.5;
    static final double FOREIGN_REGION = 0.4;
    static final int MAX_LANE = 14;

    static final int[] DX = {-1, 1, 0, 0};
    static final int[] DY = {0, 0, -1, 1};
    static final String[] DIRS = {"LEFT", "RIGHT", "UP", "DOWN"};
    static final String DIR_CHARS = "LRUD";

    static int width, height, cells;
    static int[] portalExit;
    static int myId, perPlayer;
    /** Team 1 plays in the mirror image of the map so that its choices mirror those of team 0. */
    static boolean flipX, flipY;
    static boolean symmetryKnown;
    static int[][] portalList;
    static boolean[] wall;
    static char[] owner;

    // current turn
    static double[] val;
    static int[] occupant;      // robot index on a square, -1 if none
    static int[][] robots;      // id, owner, x, y, stun, cooldown
    static int[][] bombs;       // id, owner, x, y, dir, fuse
    static boolean[] danger;    // squares a bomb reaches this turn
    static boolean[] reserved;  // destinations of my robots already planned
    static double[] bombValue;
    static int[] bombDir, bombFuse;

    public static void main(String[] args) {
        Scanner in = new Scanner(System.in);
        myId = in.nextInt();
        width = in.nextInt();
        height = in.nextInt();
        perPlayer = in.nextInt();
        cells = width * height;
        int portalCount = in.nextInt();
        portalList = new int[portalCount][4];
        for (int i = 0; i < portalCount; i++) {
            for (int j = 0; j < 4; j++) {
                portalList[i][j] = in.nextInt();
            }
        }
        while (true) {
            in.nextInt();
            in.nextInt();
            in.nextInt();
            String[] rows = new String[height];
            for (int y = 0; y < height; y++) {
                rows[y] = in.next();
            }
            int robotCount = in.nextInt();
            int[][] rawRobots = new int[robotCount][6];
            for (int i = 0; i < robotCount; i++) {
                for (int j = 0; j < 6; j++) {
                    rawRobots[i][j] = in.nextInt();
                }
            }
            if (!symmetryKnown) {
                detectSymmetry(rows, rawRobots);
            }
            wall = new boolean[cells];
            owner = new char[cells];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int c = canon(x, y);
                    wall[c] = rows[y].charAt(x) == '#';
                    owner[c] = rows[y].charAt(x);
                }
            }
            robots = rawRobots;
            occupant = new int[cells];
            Arrays.fill(occupant, -1);
            for (int i = 0; i < robotCount; i++) {
                int c = canon(robots[i][2], robots[i][3]);
                robots[i][2] = c % width;
                robots[i][3] = c / width;
                occupant[c] = i;
            }
            int bombCount = in.nextInt();
            bombs = new int[bombCount][6];
            for (int i = 0; i < bombCount; i++) {
                for (int j = 0; j < 6; j++) {
                    bombs[i][j] = j == 4 ? DIR_CHARS.indexOf(in.next().charAt(0)) : in.nextInt();
                }
                int c = canon(bombs[i][2], bombs[i][3]);
                bombs[i][2] = c % width;
                bombs[i][3] = c / width;
                bombs[i][4] = flipDir(bombs[i][4]);
            }
            play();
        }
    }

    // ------------------------------------------------------------------ team-canonical frame

    /** Index of the square (x, y) in the frame of the reader (mirrored for team 1). */
    static int canon(int x, int y) {
        return (flipY ? height - 1 - y : y) * width + (flipX ? width - 1 - x : x);
    }

    /** The mapping is its own inverse: maps a direction between the real and the canonical frame. */
    static int flipDir(int d) {
        if (d < 2) {
            return flipX ? d ^ 1 : d;
        }
        return flipY ? d ^ 1 : d;
    }

    /** Team 1 detects the symmetry of the map (mirror or half-turn) and plays through it. */
    static void detectSymmetry(String[] rows, int[][] rs) {
        symmetryKnown = true;
        if (myId % 2 == 1) {
            boolean mirror = true, half = true;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    boolean w = rows[y].charAt(x) == '#';
                    mirror &= w == (rows[y].charAt(width - 1 - x) == '#');
                    half &= w == (rows[height - 1 - y].charAt(width - 1 - x) == '#');
                }
            }
            for (int[] a : rs) {
                for (int[] b : rs) {
                    if (a[1] == 0 && b[1] == 2 && a[0] % perPlayer == b[0] % perPlayer) {
                        mirror &= b[2] == width - 1 - a[2] && b[3] == a[3];
                        half &= b[2] == width - 1 - a[2] && b[3] == height - 1 - a[3];
                    }
                }
            }
            flipX = true;
            flipY = !mirror && half;
        }
        portalExit = new int[cells];
        Arrays.fill(portalExit, -1);
        for (int[] p : portalList) {
            portalExit[canon(p[0], p[1])] = canon(p[2], p[3]);
        }
    }

    // ------------------------------------------------------------------ one turn

    static void play() {
        val = new double[cells];
        for (int c = 0; c < cells; c++) {
            val[c] = wall[c] ? 0 : owner[c] == '0' ? 0 : owner[c] == '1' ? ENEMY_VALUE : 1;
        }
        danger = new boolean[cells];
        reserved = new boolean[cells];
        for (int[] b : bombs) {
            List<Integer> path = bombPath(b, 2);
            for (int c : path) {
                danger[c] = true;
            }
            if (BOMBS && b[1] <= 1) {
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
        StringBuilder out = new StringBuilder();
        for (int r : mine) {
            out.append(toReal(decide(r, teamDist))).append('\n');
        }
        System.out.print(out);
        System.out.flush();
    }

    /** Translates a command of the canonical frame into the real frame. */
    static String toReal(String cmd) {
        String[] w = cmd.split(" ");
        if (w.length > 1 && (w[0].equals("MOVE") || w[0].equals("BOMB"))) {
            w[1] = DIRS[flipDir(Arrays.asList(DIRS).indexOf(w[1]))];
        }
        return String.join(" ", w);
    }

    /** Marks the cone of a friendly bomb in flight as already mine. */
    static void claim(int[] bomb) {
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

    /** Squares a bomb enters during the next steps (it stops at walls, robots and when its fuse runs out). */
    static List<Integer> bombPath(int[] b, int steps) {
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

    static boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    /** Squares painted by a bomb exploding on square p after rolling in direction d. */
    static List<Integer> cone(int p, int d) {
        List<Integer> list = new ArrayList<>(4);
        int x = p % width, y = p / width;
        int bx = x - DX[d], by = y - DY[d];
        add(list, x, y);
        add(list, bx, by);
        add(list, bx + DY[d], by + DX[d]);
        add(list, bx - DY[d], by - DX[d]);
        return list;
    }

    static void add(List<Integer> list, int x, int y) {
        if (inside(x, y) && !wall[y * width + x]) {
            list.add(y * width + x);
        }
    }

    // ------------------------------------------------------------------ search

    /** Breadth-first search with portals. first[c] is the direction of the first step towards c. */
    static void bfs(int start, boolean avoidRobots, int[] dist, int[] first) {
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

    /** Distance of every robot of my team to every square (stun turns count as distance). */
    static int[][] teamDistances() {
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

    /** Best bomb launched from every square (value of the cone, direction and fuse). */
    static void computeBombValues(int self) {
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
                    double bonus = 0;
                    boolean stop = false;
                    if (occupant[p] >= 0 && occupant[p] != self) {
                        int[] o = robots[occupant[p]];
                        stop = true;
                        if (o[1] <= 1) {
                            bonus = -8;
                        } else {
                            bonus = o[4] > 0 ? 3 : n <= 2 ? 1.5 : 0.6;
                        }
                    }
                    double v = bonus;
                    for (int q : cone(p, d)) {
                        v += val[q];
                    }
                    if (v > bombValue[c]) {
                        bombValue[c] = v;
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

    static String bombCommand(int c) {
        return "BOMB " + DIRS[bombDir[c]] + " " + bombFuse[c];
    }

    /** Reserve the effects of a planned bomb so that the next robot does not repeat it. */
    static void spend(int c) {
        int p = c;
        for (int n = 0; n < bombFuse[c]; n++) {
            p += DX[bombDir[c]] + DY[bombDir[c]] * width;
        }
        for (int q : cone(p, bombDir[c])) {
            val[q] = 0;
        }
    }

    // ------------------------------------------------------------------ decision

    static String decide(int r, int[][] teamDist) {
        int[] me = robots[r];
        int cur = me[3] * width + me[2];
        if (me[4] > 0) {
            reserved[cur] = true;
            return "WAIT";
        }
        if (BOMBS) {
            computeBombValues(r);
        }
        // relay a teammate bomb that is about to reach me instead of being stunned by it
        if (RELAY) {
            for (int[] b : bombs) {
                if (b[1] <= 1 && bombPath(b, 2).contains(cur) && firstRobotOnPath(b) == r) {
                    reserved[cur] = true;
                    String cmd = bombCommand(cur);
                    spend(cur);
                    return cmd;
                }
            }
        }
        int[] dist = new int[cells], first = new int[cells];
        bfs(cur, true, dist, first);
        double[] weight = new double[cells];
        Arrays.fill(weight, 1);
        {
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
                } else if (LEVEL == 1 || dist[c] >= 0 && dist[c] <= 2) {
                    weight[c] = 0;   // a teammate takes it: never fight for the same square
                } else {
                    weight[c] = TEAMWORK ? FOREIGN_REGION : 1;
                }
            }
        }
        double duo = DUO ? duoShare(r) : 0;
        double paintHere = Math.max(val[cur], duo);
        int target = -1;
        for (int attempt = 0; attempt < 2 && target < 0; attempt++) {
            if (attempt == 1) {
                Arrays.fill(weight, 1);   // nothing left in my region: go anywhere
            }
            double bestScore = 0;
            for (int c = 0; c < cells; c++) {
                if (dist[c] < 0 || wall[c] || weight[c] == 0) {
                    continue;
                }
                double g = c == cur ? paintHere : val[c];
                if (BOMBS && me[5] <= dist[c] && (!LOCAL_BOMB || c == cur)) {
                    g = Math.max(g, bombValue[c] >= BOMB_MIN ? bombValue[c] : 0);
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
            if (BOMBS && me[5] == 0 && bombValue[cur] >= BOMB_MIN && bombValue[cur] >= paintHere) {
                command = bombCommand(cur);
                spend(cur);
            } else {
                command = "PAINT";
                val[cur] = 0;
            }
        } else if (target >= 0) {
            command = "MOVE " + DIRS[first[target]];
            destination = step(cur, first[target]);
            val[target] = 0;
        } else {
            command = "WAIT";
        }
        if (DODGE && danger[destination]) {
            String safe = safeMove(r, cur, dist, first, weight);
            if (safe != null) {
                command = safe;
                destination = step(cur, Arrays.asList(DIRS).indexOf(safe.substring(5)));
            }
        }
        reserved[destination] = true;
        return command;
    }

    static int step(int c, int d) {
        int n = (c / width + DY[d]) * width + c % width + DX[d];
        return portalExit[n] >= 0 ? portalExit[n] : n;
    }

    static int firstRobotOnPath(int[] bomb) {
        List<Integer> path = bombPath(bomb, 2);
        return path.isEmpty() ? -1 : occupant[path.get(path.size() - 1)];
    }

    /** Best move that ends on a square no bomb reaches this turn, or null. */
    static String safeMove(int r, int cur, int[] dist, int[] first, double[] weight) {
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
            double v = val[dest] * weight[dest] + 0.01;
            if (v > bestValue) {
                bestValue = v;
                best = "MOVE " + DIRS[d];
            }
        }
        return best;
    }

    /** Value per robot of painting side by side with a ready teammate, 0 if there is no partner. */
    static double duoShare(int r) {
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
