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

    // ------------------------------------------------------------------ tuning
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
    /** A shot must gain at least this much to be considered. */
    static final double MIN_SHOT_GAIN = 2.5;
    /** Share of the weight of the neighbouring squares added to the weight of a square. */
    static final double NEIGHBOUR_WEIGHT = 0.3;
    /** Value of a bomb we can reach one turn after the enemy, and potential left once a bomb is taken. */
    static final double LATE_BOMB_FACTOR = 0.5;
    static final double BOMB_TAKEN_POTENTIAL_FACTOR = 0.5;
    /** Enemy distance from which the far bonus is maxed, and distance of an enemy "in our territory". */
    static final int FAR_DISTANCE_CAP = 8;
    static final int INTRUDER_DISTANCE = 2;
    /** Captures of at least this many squares are announced in the robot message. */
    static final int ANNOUNCED_CAPTURE = 4;

    // ------------------------------------------------------------------ rules
    static final int MAX_CAPTURE = 25;
    static final int SHOOT_RANGE = 4;
    static final int SHOOT_COOLDOWN = 5;
    static final int BOMB_RADIUS = 2;
    static final int MAX_TURN = 100;

    // ------------------------------------------------------------------ technical constants
    static final String[] DIRS = {"LEFT", "RIGHT", "UP", "DOWN"};
    static final int[] DX = {-1, 1, 0, 0};
    static final int[] DY = {0, 0, -1, 1};
    static final int INF = 9999;
    /** Squares owners in {@link #owner}. */
    static final byte NEUTRAL = 0, MINE = 1, ENEMY = 2, WALL = 3;
    /** Fields of a robot array: {id, owner (0 = me), square, stun, cooldown}. */
    static final int ID = 0, OWNER = 1, POS = 2, STUN = 3, COOLDOWN = 4;
    static final int MAX_ROBOT_IDS = 6;
    /** Actions of the search: 0-3 move, 4-7 shoot (direction = action & 3). */
    static final int ACTIONS = 8;
    static final int SWEEP_LIMIT = 200;
    static final long WARM_UP_NANOS = 250_000_000L;
    static final int WARM_UP_TURNS = 40;

    // ------------------------------------------------------------------ map (constant during the game)
    static int width, height, n, words, robotsPerPlayer;
    /** Neighbour of each square in each direction, -1 for walls and the outside. */
    static int[][] next;
    /** Exit of the portal on each square, -1 if none. */
    static int[] portal;
    static boolean[] wall;
    /** Walking distance between every pair of squares (portals used, robots ignored). */
    static short[][] dist;
    static double[] gammaPow = new double[200];

    // ------------------------------------------------------------------ state of the turn
    static int turn;
    /** Owner of each square, see {@link #NEUTRAL}. */
    static byte[] owner;
    static long[] mineBits;
    static List<int[]> myRobots, enemyRobots;
    /** Squares an enemy robot stands on, or may walk into before a zone closes. */
    static boolean[] enemyNear;
    /** Turns an enemy robot needs to reach each square. */
    static int[] enemyDist;
    /** Owner of the robot on each square, -1 if none. */
    static int[] robotAt;
    static List<Integer> bombs;
    static boolean[] danger;
    /** Value of each square for the potential field, and the field itself. */
    static double[] weight;
    static double[] potentialField;

    // ------------------------------------------------------------------ memory between turns
    /** Last position of each robot and the direction it tried to move in. */
    static int[] lastPos = new int[MAX_ROBOT_IDS];
    static int[] lastDir = new int[MAX_ROBOT_IDS];

    // scratch for flood fills
    static int[] mark, queue;
    static int stamp;

    // ------------------------------------------------------------------ input

    public static void main(String[] args) throws IOException {
        Tokens tk = new Tokens(new BufferedReader(new InputStreamReader(System.in)));
        readInit(tk);
        boolean first = true;
        while (true) {
            readTurn(tk, first);
            first = false;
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

    static void readInit(Tokens tk) throws IOException {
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
    }

    static void readTurn(Tokens tk, boolean first) throws IOException {
        turn = tk.nextInt();
        tk.nextInt(); // my score
        tk.nextInt(); // enemy score
        readBoard(tk);
        if (first) {
            initMap();
        }
        readRobots(tk);
        bombs = new ArrayList<>();
        int bombCount = tk.nextInt();
        for (int i = 0; i < bombCount; i++) {
            int x = tk.nextInt(), y = tk.nextInt();
            bombs.add(y * width + x);
        }
    }

    static void readBoard(Tokens tk) throws IOException {
        owner = new byte[n];
        for (int y = 0; y < height; y++) {
            String row = tk.next();
            for (int x = 0; x < width; x++) {
                char c = row.charAt(x);
                owner[y * width + x] = c == '#' ? WALL : c == '0' ? MINE : c == '1' ? ENEMY : NEUTRAL;
            }
        }
    }

    static void readRobots(Tokens tk) throws IOException {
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
    }

    /** The first turn has 1 s: think a few times for nothing so that the JIT compiles the search. */
    static void warmUp() {
        long start = System.nanoTime();
        int[] savedPos = lastPos.clone(), savedDir = lastDir.clone();
        for (int i = 0; i < WARM_UP_TURNS && System.nanoTime() - start < WARM_UP_NANOS; i++) {
            decide();
        }
        lastPos = savedPos;
        lastDir = savedDir;
        // move the big tables (distances) out of the young generation now rather than during a turn
        System.gc();
    }

    // ------------------------------------------------------------------ map

    static void initMap() {
        wall = new boolean[n];
        for (int c = 0; c < n; c++) {
            wall[c] = owner[c] == WALL;
        }
        buildNeighbours();
        dist = new short[n][];
        for (int s = 0; s < n; s++) {
            dist[s] = distancesFrom(s);
        }
    }

    static void buildNeighbours() {
        next = new int[n][4];
        for (int c = 0; c < n; c++) {
            int x = c % width, y = c / width;
            for (int d = 0; d < 4; d++) {
                int nx = x + DX[d], ny = y + DY[d];
                next[c][d] = nx < 0 || ny < 0 || nx >= width || ny >= height || wall[ny * width + nx] ? -1
                        : ny * width + nx;
            }
        }
    }

    /** Breadth-first search from a square, portals used. */
    static short[] distancesFrom(int s) {
        short[] d = new short[n];
        Arrays.fill(d, (short) INF);
        if (wall[s]) {
            return d;
        }
        d[s] = 0;
        int head = 0, tail = 0;
        queue[tail++] = s;
        while (head < tail) {
            int c = queue[head++];
            for (int dir = 0; dir < 4; dir++) {
                int t = land(c, dir);
                if (t >= 0 && d[t] == INF) {
                    d[t] = (short) (d[c] + 1);
                    queue[tail++] = t;
                }
            }
        }
        return d;
    }

    /** Square reached by a step (after a portal), -1 if the step is blocked by a wall. */
    static int land(int c, int d) {
        int t = next[c][d];
        return t < 0 ? -1 : portal[t] >= 0 ? portal[t] : t;
    }

    static boolean has(long[] bits, int c) {
        return (bits[c >> 6] & (1L << c)) != 0;
    }

    static void set(long[] bits, int c) {
        bits[c >> 6] |= 1L << c;
    }

    /** Points of a square when it becomes ours: 2 for an enemy square (a swing), 1 otherwise. */
    static int paintValue(int c) {
        return owner[c] == ENEMY ? 2 : 1;
    }

    // ------------------------------------------------------------------ decision

    static String[] decide() {
        prepareBoard();
        String[] commands = new String[myRobots.size()];
        long[] claimed = mineBits.clone();
        boolean[] reserved = new boolean[n];
        for (int i : planningOrder(claimed, reserved)) {
            commands[i] = commandOf(i, claimed, reserved);
        }
        return commands;
    }

    /** Fills what the search needs to know of the board: our squares, enemy reach, line of fire. */
    static void prepareBoard() {
        mineBits = new long[words];
        for (int c = 0; c < n; c++) {
            if (owner[c] == MINE) {
                set(mineBits, c);
            }
        }
        computeEnemyReach();
        computeDanger();
    }

    static void computeEnemyReach() {
        enemyNear = new boolean[n];
        enemyDist = new int[n];
        Arrays.fill(enemyDist, INF);
        for (int[] e : enemyRobots) {
            enemyNear[e[POS]] = true;
            if (CAREFUL_CAPTURES && e[STUN] == 0) {
                for (int d = 0; d < 4; d++) {
                    int t = land(e[POS], d);
                    if (t >= 0) {
                        enemyNear[t] = true;
                    }
                }
            }
            for (int c = 0; c < n; c++) {
                enemyDist[c] = Math.min(enemyDist[c], dist[e[POS]][c] + e[STUN]);
            }
        }
    }

    /** Squares in the line of fire of an enemy robot ready to shoot (a robot of ours stops the shot). */
    static void computeDanger() {
        danger = new boolean[n];
        if (!DODGE || LEAGUE < 3) {
            return;
        }
        for (int[] e : enemyRobots) {
            if (e[STUN] > 0 || e[COOLDOWN] > 0) {
                continue;
            }
            for (int d = 0; d < 4; d++) {
                int c = e[POS];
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

    /** Robots by decreasing value of their best plan (by id when ORDER_BY_VALUE is off). */
    static Integer[] planningOrder(long[] claimed, boolean[] reserved) {
        Integer[] order = new Integer[myRobots.size()];
        double[] value = new double[order.length];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
            if (ORDER_BY_VALUE && myRobots.get(i)[STUN] == 0 && order.length > 1) {
                // the robot with the best opportunity chooses first
                computeWeights(i, claimed);
                Plan alone = search(myRobots.get(i), claimed, reserved, -1);
                value[i] = alone == null ? 0 : alone.score;
            }
        }
        Arrays.sort(order, (a, b) -> Double.compare(value[b], value[a]));
        return order;
    }

    /** Plans the robot, books what it paints and where it stands, and returns its command. */
    static String commandOf(int index, long[] claimed, boolean[] reserved) {
        int[] robot = myRobots.get(index);
        int id = robot[ID] % MAX_ROBOT_IDS;
        if (robot[STUN] > 0) {
            return wait(robot, reserved);
        }
        int blockedDir = lastPos[id] == robot[POS] ? lastDir[id] : -1;
        computeWeights(index, claimed);
        Plan plan = search(robot, claimed, reserved, blockedDir);
        if (plan == null) {
            return wait(robot, reserved);
        }
        for (int w = 0; w < words; w++) {
            claimed[w] |= plan.bits[w];
        }
        String command;
        if (plan.shoot) {
            reserved[robot[POS]] = true;
            lastPos[id] = -1;
            command = "SHOOT " + DIRS[plan.dir];
        } else {
            reserved[land(robot[POS], plan.dir)] = true;
            lastPos[id] = robot[POS];
            lastDir[id] = plan.dir;
            command = "MOVE " + DIRS[plan.dir];
        }
        return plan.capture >= ANNOUNCED_CAPTURE ? command + " +" + plan.capture : command;
    }

    static String wait(int[] robot, boolean[] reserved) {
        reserved[robot[POS]] = true;
        lastPos[robot[ID] % MAX_ROBOT_IDS] = -1;
        return "WAIT";
    }

    // ------------------------------------------------------------------ beam search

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
        return new Search(robot, claimed, reserved, blockedDir).run();
    }

    /** Beam search over the moves and shots of one robot. */
    static final class Search {
        /** Gain of an action that is not possible or not worth considering. */
        static final double REJECTED = -1e18;
        final int[] robot;
        final long[] claimed;
        final boolean[] reserved;
        final int blockedDir;
        /** Nothing counts after the last turn. */
        final int maxDepth = Math.min(DEPTH, MAX_TURN + 1 - turn);
        final double potentialWeight = turn + DEPTH > MAX_TURN ? 0 : POTENTIAL_WEIGHT;
        final Set<Long> seen = new HashSet<>();

        Search(int[] robot, long[] claimed, boolean[] reserved, int blockedDir) {
            this.robot = robot;
            this.claimed = claimed;
            this.reserved = reserved;
            this.blockedDir = blockedDir;
        }

        Plan run() {
            Node root = new Node();
            root.pos = robot[POS];
            root.cooldown = SHOOT ? robot[COOLDOWN] : INF;
            root.bits = claimed.clone();
            root.firstDir = -1;
            List<Node> beam = new ArrayList<>();
            beam.add(root);
            Node best = null;
            for (int depth = 0; depth < maxDepth; depth++) {
                List<Node> children = expand(beam, depth);
                if (children.isEmpty()) {
                    break;
                }
                children.sort((x, y) -> Double.compare(y.rank, x.rank));
                beam = children.size() > BEAM ? new ArrayList<>(children.subList(0, BEAM)) : children;
                if (best == null || beam.get(0).rank > best.rank || depth == maxDepth - 1) {
                    best = beam.get(0);
                }
            }
            return best == null ? null : planOf(best);
        }

        static Plan planOf(Node best) {
            Plan plan = new Plan();
            plan.dir = best.firstDir;
            plan.shoot = best.firstShoot;
            plan.bits = best.bits;
            plan.score = best.score;
            plan.capture = best.firstShoot ? 0 : best.firstCapture - 1;
            return plan;
        }

        /** Children of every node of the beam, without the positions already reached. */
        List<Node> expand(List<Node> beam, int depth) {
            List<Node> children = new ArrayList<>();
            seen.clear();
            for (Node node : beam) {
                for (int a = 0; a < ACTIONS; a++) {
                    Node child = child(node, a >= 4, a & 3, depth);
                    if (child != null && seen.add(key(child))) {
                        children.add(child);
                    }
                }
            }
            return children;
        }

        /** The node after an action, null if the action is not possible or not worth it. */
        Node child(Node node, boolean shoot, int d, int depth) {
            if (shoot && node.cooldown > 0) {
                return null;
            }
            Node child = new Node();
            child.bits = node.bits.clone();
            child.bombsTaken = node.bombsTaken;
            double gain = shoot ? shootGain(node, child, d, depth) : moveGain(node, child, d, depth);
            if (gain == REJECTED) {
                return null;
            }
            child.score = node.score + gammaPow[depth] * gain;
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
            return child;
        }

        /** Sets the position of a shooting child. Gain of the shot, REJECTED if it is not worth it. */
        double shootGain(Node node, Node child, int d, int depth) {
            child.pos = node.pos;
            child.cooldown = SHOOT_COOLDOWN;
            double gain = shot(child, robot[POS], d, depth);
            return gain < MIN_SHOT_GAIN ? REJECTED : gain;
        }

        /** Sets the position of a moving child. Gain of the move, REJECTED if it is not possible. */
        double moveGain(Node node, Node child, int d, int depth) {
            int t = land(node.pos, d);
            if (t < 0) {
                return REJECTED;
            }
            if (depth == 0 && (reserved[t] || d == blockedDir || stunnedEnemyAt(t))) {
                return REJECTED;
            }
            child.pos = t;
            child.cooldown = Math.max(0, node.cooldown - 1);
            double gain = paint(child.bits, t);
            for (int b = 0; b < bombs.size(); b++) {
                if (bombs.get(b) == t && (child.bombsTaken & (1 << b)) == 0) {
                    child.bombsTaken |= 1 << b;
                    gain += blast(child.bits, t);
                }
            }
            if (depth == 0 && danger[t]) {
                gain -= DODGE_PENALTY;
            }
            return gain;
        }

        /** Identifies equivalent nodes: same square, same paint, same bombs, shot ready or not. */
        static long key(Node child) {
            return child.pos * 1000003L + Arrays.hashCode(child.bits) * 31L + child.bombsTaken
                    + (child.cooldown == 0 ? 7 : 0);
        }
    }

    static boolean stunnedEnemyAt(int c) {
        for (int[] e : enemyRobots) {
            if (e[POS] == c && e[STUN] > 0) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ simulation

    /** Value of a square becoming ours. */
    static double value(long[] bits, int c) {
        return has(bits, c) ? 0 : paintValue(c);
    }

    /** Paints a square and captures the zones it closes. Returns the gain. */
    static double paint(long[] bits, int c) {
        double gain = value(bits, c);
        if (gain == 0) {
            return 0;
        }
        set(bits, c);
        stamp++;
        for (int d = 0; d < 4; d++) {
            int s = next[c][d];
            if (s < 0 || mark[s] == stamp || has(bits, s)) {
                continue;
            }
            int size = floodZone(bits, s);
            if (size > 0) {
                gain += claimZone(bits, size);
            }
        }
        return gain;
    }

    /**
     * Flood fill of the unpainted zone around a square into {@link #queue}. Returns its size, or -1
     * if it cannot be captured (too big, or an enemy robot is or may come in).
     */
    static int floodZone(long[] bits, int s) {
        int head = 0, tail = 0;
        queue[tail++] = s;
        mark[s] = stamp;
        while (head < tail) {
            int x = queue[head++];
            if (enemyNear[x]) {
                return -1;
            }
            for (int e = 0; e < 4; e++) {
                int y = next[x][e];
                if (y < 0 || mark[y] == stamp || has(bits, y)) {
                    continue;
                }
                if (tail >= MAX_CAPTURE) {
                    return -1;
                }
                mark[y] = stamp;
                queue[tail++] = y;
            }
        }
        return tail;
    }

    /** Paints the squares of the zone found by {@link #floodZone}. Returns their value. */
    static double claimZone(long[] bits, int size) {
        double gain = 0;
        for (int i = 0; i < size; i++) {
            int x = queue[i];
            gain += paintValue(x);
            set(bits, x);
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
                        gain += stunGain(c);
                    }
                }
                break;
            }
            gain += paint(child.bits, c);
        }
        return gain;
    }

    /** Value of stunning the enemy robots on a square (those already stunned do not count). */
    static double stunGain(int c) {
        double gain = 0;
        for (int[] e : enemyRobots) {
            if (e[POS] == c && e[STUN] == 0) {
                gain += STUN_VALUE;
            }
        }
        return gain;
    }

    // ------------------------------------------------------------------ potential field

    /**
     * Value of the squares for the robot: squares to paint around, bombs, intruders to repel, less
     * for squares a teammate is closer to. Then spreads it into {@link #potentialField}.
     */
    static void computeWeights(int index, long[] claimed) {
        weight = new double[n];
        int me = myRobots.get(index)[POS];
        for (int c = 0; c < n; c++) {
            if (!wall[c] && dist[me][c] < INF) {
                weight[c] = squareWeight(c, index, me, claimed);
            }
        }
        addBombWeights(me, claimed);
        spreadPotential();
    }

    static double squareWeight(int c, int index, int me, long[] claimed) {
        double w = 0;
        if (!has(claimed, c)) {
            w = paintValue(c);
            for (int d = 0; d < 4; d++) {
                int t = next[c][d];
                if (t >= 0 && !has(claimed, t)) {
                    w += NEIGHBOUR_WEIGHT * paintValue(t);
                }
            }
        }
        if (w > 0 && owner[c] == ENEMY) {
            // enemy paint far from enemy robots is easier to cut off
            w *= 1 + FAR_BONUS * Math.min(enemyDist[c], FAR_DISTANCE_CAP) / (double) FAR_DISTANCE_CAP;
        }
        if (owner[c] == MINE && enemyDist[c] <= INTRUDER_DISTANCE) {
            // an enemy robot in our territory: go and protect it
            w += GUARD_WEIGHT;
        }
        if (w != 0 && SPLIT && teammateCloser(index, me, c)) {
            w *= SPLIT_FACTOR;
        }
        return w;
    }

    static boolean teammateCloser(int index, int me, int c) {
        for (int j = 0; j < myRobots.size(); j++) {
            if (j != index && dist[myRobots.get(j)[POS]][c] < dist[me][c]) {
                return true;
            }
        }
        return false;
    }

    /** Bombs we can reach before the enemy (or just after it, for half the value). */
    static void addBombWeights(int me, long[] claimed) {
        for (int b : bombs) {
            int mine = dist[me][b];
            int theirs = INF;
            for (int[] e : enemyRobots) {
                theirs = Math.min(theirs, dist[e[POS]][b]);
            }
            if (mine <= theirs + 1) {
                weight[b] += blast(claimed.clone(), b) * (mine <= theirs ? 1 : LATE_BOMB_FACTOR);
            }
        }
    }

    /**
     * Potential of a square: best weight reachable, discounted by the distance:
     * potential(p) = max(weight(p), GAMMA * max potential(next squares)), relaxed until stable.
     */
    static void spreadPotential() {
        potentialField = weight.clone();
        boolean changed = true;
        for (int sweep = 0; changed && sweep < SWEEP_LIMIT; sweep++) {
            changed = false;
            for (int i = 0; i < n; i++) {
                int p = sweep % 2 == 0 ? i : n - 1 - i;
                if (!wall[p]) {
                    changed |= relax(p);
                }
            }
        }
    }

    /** Raises the potential of a square from its neighbours. Returns whether it changed. */
    static boolean relax(int p) {
        double best = potentialField[p];
        for (int d = 0; d < 4; d++) {
            int t = land(p, d);
            if (t >= 0 && potentialField[t] * GAMMA > best) {
                best = potentialField[t] * GAMMA;
            }
        }
        if (best > potentialField[p]) {
            potentialField[p] = best;
            return true;
        }
        return false;
    }

    static double potential(Node node) {
        double p = potentialField[node.pos];
        return node.bombsTaken != 0 ? p * BOMB_TAKEN_POTENTIAL_FACTOR : p;
    }

    // ------------------------------------------------------------------ tokens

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
