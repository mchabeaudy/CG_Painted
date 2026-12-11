import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.StringTokenizer;

/**
 * Boss of league 4.
 *
 * Every robot plans its next 7 turns with a beam search over its possible moves and shots: the
 * simulation paints the squares on the way (enemy paint is worth 2, a 2 points swing), picks up
 * bombs, stuns the enemy robots in the line of fire and applies the exact capture rule (a zone of
 * at most 25 squares not painted by us and without enemy robot is captured), so the robots draw
 * loops and cuts that close areas, with paint or with shots. A potential field guides the robots
 * beyond the search horizon: squares to paint (enemy paint far from the enemy robots first),
 * bombs we can reach first, and our own territory around an enemy intruder (an area holding one
 * of our robots cannot be captured, and the intruder gets shot).
 *
 * Coordination: the robot with the best opportunity plans first, the next ones see its planned
 * paint as already done (no duplicate work, and joint captures) and prefer the squares they are
 * the closest to, so the robots split the map. Moves that end in the line of fire of an enemy
 * robot ready to shoot are avoided. Fully deterministic.
 */
class Player {

    // ------------------------------------------------------------------ configuration
    static final int LEAGUE = 4;
    /** Width and depth of the beam search. */
    static final int BEAM = 36;
    static final int DEPTH = 7;
    /** Robots consider the squares their teammates are closer to as less interesting. */
    static final boolean SPLIT = true;
    /** Plan first the robot with the best opportunity (otherwise by robot id). */
    static final boolean ORDER_BY_VALUE = true;
    static final double SPLIT_FACTOR = 0.35;
    static final boolean SHOOT = LEAGUE >= 3;
    /** Avoid ending a move in the line of fire of an enemy robot that can shoot. */
    static final boolean DODGE = true;
    /**
     * Zones next to an enemy robot that can move are not counted as capturable (it could walk in:
     * a zone holding an enemy robot is never captured).
     */
    static final boolean CAREFUL_CAPTURES = true;

    static final double GAMMA = 0.88;
    static final double POTENTIAL_WEIGHT = 0.4;
    static final double STUN_VALUE = 4.0;
    /** Enemy paint far from the enemy robots is worth up to (1 + FAR_BONUS) times more. */
    static final double FAR_BONUS = 1.0;
    /**
     * Value of our squares next to an enemy robot: robots come back to protect our territory (an
     * area holding one of our robots cannot be captured) and to shoot the intruder.
     */
    static final double GUARD_WEIGHT = 2.0;
    static final double DODGE_PENALTY = 2.5;

    // ------------------------------------------------------------------ rules
    static final int MAX_CAPTURE = 25;
    static final int SHOOT_RANGE = 4;
    static final int SHOOT_COOLDOWN = 5;
    static final int BOMB_RADIUS = 2;

    static final String[] DIRS = {"LEFT", "RIGHT", "UP", "DOWN"};
    static final int[] DX = {-1, 1, 0, 0};
    static final int[] DY = {0, 0, -1, 1};
    static final int INF = 9999;

    static int width, height, n, words, robotsPerPlayer;
    /** Neighbour of each square in each direction, -1 for walls and the outside. */
    static int[][] next;
    /** Exit of the portal on each square, -1 if none. */
    static int[] portal;
    static boolean[] wall;
    /** Walking distance between every pair of squares (portals used, robots ignored). */
    static short[][] dist;

    // state of the turn
    static int turn;
    /** 0 neutral, 1 mine, 2 enemy, 3 wall. */
    static byte[] owner;
    static long[] mineBits;
    static List<int[]> myRobots, enemyRobots;
    /** Squares an enemy robot stands on, or may walk into before a zone closes. */
    static boolean[] enemyNear;
    /** Turns an enemy robot needs to reach each square. */
    static int[] enemyDist;
    static int[] robotAt;
    static List<Integer> bombs;
    static boolean[] danger;
    /** Value of each square for the potential field. */
    static double[] weight;
    static double[] gammaPow = new double[200];
    /** Last position of each robot and whether it tried to move. */
    static int[] lastPos = new int[6];
    static int[] lastDir = new int[6];

    // scratch for flood fills
    static int[] mark, queue;
    static int stamp;

    public static void main(String[] args) throws IOException {
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
        Tokens tk = new Tokens(in);
        tk.nextInt(); // my id
        width = tk.nextInt();
        height = tk.nextInt();
        robotsPerPlayer = tk.nextInt();
        n = width * height;
        words = (n + 63) / 64;
        portal = new int[n];
        Arrays.fill(portal, -1);
        int portals = tk.nextInt();
        for (int i = 0; i < portals; i++) {
            int x = tk.nextInt(), y = tk.nextInt(), lx = tk.nextInt(), ly = tk.nextInt();
            portal[y * width + x] = ly * width + lx;
        }
        mark = new int[n];
        queue = new int[n];
        for (int i = 0; i < gammaPow.length; i++) {
            gammaPow[i] = Math.pow(GAMMA, i);
        }
        Arrays.fill(lastPos, -1);
        boolean first = true;
        while (true) {
            turn = tk.nextInt();
            tk.nextInt();
            tk.nextInt();
            owner = new byte[n];
            for (int y = 0; y < height; y++) {
                String row = tk.next();
                for (int x = 0; x < width; x++) {
                    char c = row.charAt(x);
                    owner[y * width + x] = (byte) (c == '#' ? 3 : c == '0' ? 1 : c == '1' ? 2 : 0);
                }
            }
            if (first) {
                initMap();
                first = false;
            }
            int robotCount = tk.nextInt();
            myRobots = new ArrayList<>();
            enemyRobots = new ArrayList<>();
            robotAt = new int[n];
            Arrays.fill(robotAt, -1);
            for (int i = 0; i < robotCount; i++) {
                int id = tk.nextInt(), own = tk.nextInt(), x = tk.nextInt(), y = tk.nextInt();
                int stun = tk.nextInt(), cooldown = tk.nextInt();
                int[] r = {id, own, y * width + x, stun, cooldown};
                (own == 0 ? myRobots : enemyRobots).add(r);
                robotAt[y * width + x] = own;
            }
            bombs = new ArrayList<>();
            int bombCount = tk.nextInt();
            for (int i = 0; i < bombCount; i++) {
                int x = tk.nextInt(), y = tk.nextInt();
                bombs.add(y * width + x);
            }
            if (turn == 1) {
                warmUp();
            }
            StringBuilder out = new StringBuilder();
            for (String command : decide()) {
                out.append(command).append('\n');
            }
            System.out.print(out);
            System.out.flush();
        }
    }

    /** The first turn has 1 s: think a few times for nothing so that the JIT compiles the search. */
    static void warmUp() {
        long start = System.nanoTime();
        int[] savedPos = lastPos.clone(), savedDir = lastDir.clone();
        for (int i = 0; i < 40 && System.nanoTime() - start < 250_000_000L; i++) {
            decide();
        }
        lastPos = savedPos;
        lastDir = savedDir;
        // move the big tables (distances) out of the young generation now rather than during a turn
        System.gc();
    }

    static void initMap() {
        wall = new boolean[n];
        for (int c = 0; c < n; c++) {
            wall[c] = owner[c] == 3;
        }
        next = new int[n][4];
        for (int c = 0; c < n; c++) {
            int x = c % width, y = c / width;
            for (int d = 0; d < 4; d++) {
                int nx = x + DX[d], ny = y + DY[d];
                next[c][d] = nx < 0 || ny < 0 || nx >= width || ny >= height || wall[ny * width + nx] ? -1
                        : ny * width + nx;
            }
        }
        dist = new short[n][];
        for (int s = 0; s < n; s++) {
            dist[s] = new short[n];
            Arrays.fill(dist[s], (short) INF);
            if (wall[s]) {
                continue;
            }
            dist[s][s] = 0;
            int head = 0, tail = 0;
            queue[tail++] = s;
            while (head < tail) {
                int c = queue[head++];
                for (int d = 0; d < 4; d++) {
                    int t = land(c, d);
                    if (t >= 0 && dist[s][t] == INF) {
                        dist[s][t] = (short) (dist[s][c] + 1);
                        queue[tail++] = t;
                    }
                }
            }
        }
    }

    /** Square reached by a step (after a portal), -1 if the step is blocked by a wall. */
    static int land(int c, int d) {
        int t = next[c][d];
        return t < 0 ? -1 : portal[t] >= 0 ? portal[t] : t;
    }

    // ------------------------------------------------------------------ decision

    static String[] decide() {
        mineBits = new long[words];
        for (int c = 0; c < n; c++) {
            if (owner[c] == 1) {
                mineBits[c >> 6] |= 1L << c;
            }
        }
        enemyNear = new boolean[n];
        enemyDist = new int[n];
        Arrays.fill(enemyDist, INF);
        for (int[] e : enemyRobots) {
            enemyNear[e[2]] = true;
            if (CAREFUL_CAPTURES && e[3] == 0) {
                for (int d = 0; d < 4; d++) {
                    int t = land(e[2], d);
                    if (t >= 0) {
                        enemyNear[t] = true;
                    }
                }
            }
            for (int c = 0; c < n; c++) {
                enemyDist[c] = Math.min(enemyDist[c], dist[e[2]][c] + e[3]);
            }
        }
        danger = new boolean[n];
        if (DODGE && LEAGUE >= 3) {
            for (int[] e : enemyRobots) {
                if (e[3] > 0 || e[4] > 0) {
                    continue;
                }
                for (int d = 0; d < 4; d++) {
                    int c = e[2];
                    for (int i = 0; i < SHOOT_RANGE; i++) {
                        c = next[c][d];
                        if (c < 0) {
                            break;
                        }
                        danger[c] = true;
                        if (robotAt[c] == 1) {
                            break;
                        }
                    }
                }
            }
        }

        String[] commands = new String[myRobots.size()];
        long[] claimed = mineBits.clone();
        boolean[] reserved = new boolean[n];
        Integer[] order = new Integer[myRobots.size()];
        double[] value = new double[myRobots.size()];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
            if (ORDER_BY_VALUE && myRobots.get(i)[3] == 0 && order.length > 1) {
                // the robot with the best opportunity chooses first
                computeWeights(i, claimed);
                Plan alone = search(myRobots.get(i), claimed, reserved, -1);
                value[i] = alone == null ? 0 : alone.score;
            }
        }
        Arrays.sort(order, (a, b) -> Double.compare(value[b], value[a]));
        for (int i : order) {
            int[] robot = myRobots.get(i);
            int id = robot[0] % 6;
            if (robot[3] > 0) {
                commands[i] = "WAIT";
                reserved[robot[2]] = true;
                lastPos[id] = -1;
                continue;
            }
            int blockedDir = lastPos[id] == robot[2] ? lastDir[id] : -1;
            computeWeights(i, claimed);
            Plan plan = search(robot, claimed, reserved, blockedDir);
            if (plan == null) {
                commands[i] = "WAIT";
                reserved[robot[2]] = true;
                lastPos[id] = -1;
                continue;
            }
            for (int w = 0; w < words; w++) {
                claimed[w] |= plan.bits[w];
            }
            if (plan.shoot) {
                reserved[robot[2]] = true;
                lastPos[id] = -1;
                commands[i] = "SHOOT " + DIRS[plan.dir];
            } else {
                int t = land(robot[2], plan.dir);
                reserved[t] = true;
                lastPos[id] = robot[2];
                lastDir[id] = plan.dir;
                commands[i] = "MOVE " + DIRS[plan.dir];
            }
            if (plan.capture >= 4) {
                commands[i] += " +" + plan.capture;
            }
        }
        return commands;
    }

    /** First action of the best plan of a robot. */
    static final class Plan {
        int dir;
        boolean shoot;
        long[] bits;
        double score;
        int capture;
    }

    static final class Node {
        int pos, cooldown, firstDir, bombsTaken, firstCapture;
        boolean firstShoot;
        long[] bits;
        double score, rank;
    }

    static Plan search(int[] robot, long[] claimed, boolean[] reserved, int blockedDir) {
        Node root = new Node();
        root.pos = robot[2];
        root.cooldown = SHOOT ? robot[4] : INF;
        root.bits = claimed.clone();
        root.firstDir = -1;
        List<Node> beam = new ArrayList<>();
        beam.add(root);
        Node best = null;
        Set<Long> seen = new HashSet<>();
        // nothing counts after the last turn
        int maxDepth = Math.min(DEPTH, 101 - turn);
        double potentialWeight = turn + DEPTH > 100 ? 0 : POTENTIAL_WEIGHT;
        for (int depth = 0; depth < maxDepth; depth++) {
            List<Node> children = new ArrayList<>();
            seen.clear();
            double g = gammaPow[depth];
            for (Node node : beam) {
                for (int a = 0; a < 8; a++) {
                    boolean shoot = a >= 4;
                    int d = a & 3;
                    if (shoot && node.cooldown > 0) {
                        continue;
                    }
                    Node child = new Node();
                    child.bits = node.bits.clone();
                    child.bombsTaken = node.bombsTaken;
                    double gain;
                    if (shoot) {
                        child.pos = node.pos;
                        child.cooldown = SHOOT_COOLDOWN;
                        gain = shot(child, robot[2], d, depth);
                        if (gain < 2.5) {
                            continue;
                        }
                    } else {
                        int t = land(node.pos, d);
                        if (t < 0) {
                            continue;
                        }
                        if (depth == 0 && (reserved[t] || d == blockedDir || stunnedEnemyAt(t))) {
                            continue;
                        }
                        child.pos = t;
                        child.cooldown = Math.max(0, node.cooldown - 1);
                        gain = paint(child.bits, t);
                        for (int b = 0; b < bombs.size(); b++) {
                            if (bombs.get(b) == t && (child.bombsTaken & (1 << b)) == 0) {
                                child.bombsTaken |= 1 << b;
                                gain += blast(child.bits, t);
                            }
                        }
                        if (depth == 0 && danger[t]) {
                            gain -= DODGE_PENALTY;
                        }
                    }
                    child.score = node.score + g * gain;
                    if (depth == 0) {
                        child.firstDir = d;
                        child.firstShoot = shoot;
                        child.firstCapture = (int) Math.round(gain);
                    } else {
                        child.firstDir = node.firstDir;
                        child.firstShoot = node.firstShoot;
                        child.firstCapture = node.firstCapture;
                    }
                    child.rank = child.score + gammaPow[depth + 1] * potentialWeight * potential(child);
                    long key = child.pos * 1000003L + Arrays.hashCode(child.bits) * 31L + child.bombsTaken
                            + (child.cooldown == 0 ? 7 : 0);
                    if (seen.add(key)) {
                        children.add(child);
                    }
                }
            }
            if (children.isEmpty()) {
                break;
            }
            children.sort((x, y) -> Double.compare(y.rank, x.rank));
            beam = children.size() > BEAM ? new ArrayList<>(children.subList(0, BEAM)) : children;
            if (best == null || beam.get(0).rank > best.rank || depth == maxDepth - 1) {
                best = beam.get(0);
            }
        }
        if (best == null) {
            return null;
        }
        Plan plan = new Plan();
        plan.dir = best.firstDir;
        plan.shoot = best.firstShoot;
        plan.bits = best.bits;
        plan.score = best.score;
        plan.capture = best.firstShoot ? 0 : best.firstCapture - 1;
        return plan;
    }

    static boolean stunnedEnemyAt(int c) {
        for (int[] e : enemyRobots) {
            if (e[2] == c && e[3] > 0) {
                return true;
            }
        }
        return false;
    }

    /** Value of a square becoming ours. */
    static double value(long[] bits, int c) {
        if ((bits[c >> 6] & (1L << c)) != 0) {
            return 0;
        }
        return owner[c] == 2 ? 2 : 1;
    }

    /** Paints a square and captures the zones it closes. Returns the gain. */
    static double paint(long[] bits, int c) {
        double gain = value(bits, c);
        if (gain == 0) {
            return 0;
        }
        bits[c >> 6] |= 1L << c;
        stamp++;
        for (int d = 0; d < 4; d++) {
            int s = next[c][d];
            if (s < 0 || mark[s] == stamp || (bits[s >> 6] & (1L << s)) != 0) {
                continue;
            }
            int head = 0, tail = 0;
            queue[tail++] = s;
            mark[s] = stamp;
            boolean capturable = true;
            outer:
            while (head < tail) {
                int x = queue[head++];
                if (enemyNear[x]) {
                    capturable = false;
                    break;
                }
                for (int e = 0; e < 4; e++) {
                    int y = next[x][e];
                    if (y < 0 || mark[y] == stamp || (bits[y >> 6] & (1L << y)) != 0) {
                        continue;
                    }
                    if (tail >= MAX_CAPTURE) {
                        capturable = false;
                        break outer;
                    }
                    mark[y] = stamp;
                    queue[tail++] = y;
                }
            }
            if (capturable) {
                for (int i = 0; i < tail; i++) {
                    int x = queue[i];
                    gain += owner[x] == 2 ? 2 : 1;
                    bits[x >> 6] |= 1L << x;
                }
            }
        }
        return gain;
    }

    static double blast(long[] bits, int center) {
        double gain = 0;
        int cx = center % width, cy = center / width;
        for (int dy = -BOMB_RADIUS; dy <= BOMB_RADIUS; dy++) {
            for (int dx = -BOMB_RADIUS; dx <= BOMB_RADIUS; dx++) {
                int x = cx + dx, y = cy + dy;
                if (Math.abs(dx) + Math.abs(dy) <= BOMB_RADIUS && x >= 0 && y >= 0 && x < width && y < height
                        && !wall[y * width + x]) {
                    gain += paint(bits, y * width + x);
                }
            }
        }
        return gain;
    }

    /** Paints the line of a shot. Returns the gain (stun included). */
    static double shot(Node child, int self, int d, int depth) {
        double gain = 0;
        int c = child.pos;
        for (int i = 0; i < SHOOT_RANGE; i++) {
            c = next[c][d];
            if (c < 0) {
                break;
            }
            int robot = robotAt[c];
            if (robot >= 0 && c != self) {
                if (depth == 0) {
                    gain += paint(child.bits, c);
                    if (robot == 1) {
                        for (int[] e : enemyRobots) {
                            if (e[2] == c && e[3] == 0) {
                                gain += STUN_VALUE;
                            }
                        }
                    }
                }
                break;
            }
            gain += paint(child.bits, c);
        }
        return gain;
    }

    // ------------------------------------------------------------------ potential field

    static double[] potentialField;

    /**
     * Value of the squares for the robot: squares to paint around, bombs, intruders to repel, less
     * for squares a teammate is closer to.
     */
    static void computeWeights(int index, long[] claimed) {
        weight = new double[n];
        int me = myRobots.get(index)[2];
        for (int c = 0; c < n; c++) {
            if (wall[c] || dist[me][c] >= INF) {
                continue;
            }
            double w = 0;
            if ((claimed[c >> 6] & (1L << c)) == 0) {
                w = owner[c] == 2 ? 2 : 1;
                for (int d = 0; d < 4; d++) {
                    int t = next[c][d];
                    if (t >= 0 && (claimed[t >> 6] & (1L << t)) == 0) {
                        w += 0.3 * (owner[t] == 2 ? 2 : 1);
                    }
                }
            }
            if (w > 0 && owner[c] == 2) {
                // enemy paint far from enemy robots is easier to cut off
                w *= 1 + FAR_BONUS * Math.min(enemyDist[c], 8) / 8.0;
            }
            if (owner[c] == 1 && enemyDist[c] <= 2) {
                // an enemy robot in our territory: go and protect it
                w += GUARD_WEIGHT;
            }
            if (w == 0) {
                continue;
            }
            if (SPLIT) {
                for (int j = 0; j < myRobots.size(); j++) {
                    if (j != index && dist[myRobots.get(j)[2]][c] < dist[me][c]) {
                        w *= SPLIT_FACTOR;
                        break;
                    }
                }
            }
            weight[c] = w;
        }
        for (int b : bombs) {
            int mine = dist[me][b];
            int theirs = INF;
            for (int[] e : enemyRobots) {
                theirs = Math.min(theirs, dist[e[2]][b]);
            }
            if (mine <= theirs + 1) {
                weight[b] += blast(claimed.clone(), b) * (mine <= theirs ? 1 : 0.5);
            }
        }
        // potential of a square: best weight reachable, discounted by the distance:
        // potential(p) = max(weight(p), GAMMA * max potential(next squares)), relaxed until stable
        potentialField = weight.clone();
        boolean changed = true;
        for (int sweep = 0; changed && sweep < 200; sweep++) {
            changed = false;
            for (int i = 0; i < n; i++) {
                int p = sweep % 2 == 0 ? i : n - 1 - i;
                if (wall[p]) {
                    continue;
                }
                double best = potentialField[p];
                for (int d = 0; d < 4; d++) {
                    int t = land(p, d);
                    if (t >= 0 && potentialField[t] * GAMMA > best) {
                        best = potentialField[t] * GAMMA;
                    }
                }
                if (best > potentialField[p]) {
                    potentialField[p] = best;
                    changed = true;
                }
            }
        }
    }

    static double potential(Node node) {
        double p = potentialField[node.pos];
        if (node.bombsTaken != 0) {
            return p * 0.5;
        }
        return p;
    }

    // ------------------------------------------------------------------ input

    static final class Tokens {
        final BufferedReader in;
        StringTokenizer st;

        Tokens(BufferedReader in) {
            this.in = in;
        }

        String next() throws IOException {
            while (st == null || !st.hasMoreTokens()) {
                String line = in.readLine();
                if (line == null) {
                    System.exit(0);
                }
                st = new StringTokenizer(line);
            }
            return st.nextToken();
        }

        int nextInt() throws IOException {
            return Integer.parseInt(next());
        }
    }
}
