import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Scanner;

/**
 * Boss of league 1.
 * Greedy painter: each robot walks towards the most valuable square nearby.
 */
class Player {

    // ---- difficulty settings of this league ----
    /** Probability to play a random move instead of the best one. */
    static final double RANDOM_MOVE_RATE = 0.35;
    /** Extra value of a square painted by the other team (stealing it is a 2 points swing). */
    static final double ENEMY_BONUS = 0.0;
    /** Use teleports when looking for the best square. */
    static final boolean USE_TELEPORTS = false;
    /** Avoid squares that a friendly robot is closer to. */
    static final boolean COORDINATE = false;
    /** Also value the squares around a target, to head for areas with a lot to paint. */
    static final int CLUSTER_RADIUS = 0;

    static final int[] DX = {-1, 1, 0, 0};
    static final int[] DY = {0, 0, -1, 1};
    static final String[] DIRS = {"LEFT", "RIGHT", "UP", "DOWN"};

    static int width, height, myTeam, myId;
    static char[][] grid;
    static boolean[][] blocked;
    static int[][] tpExit;
    static final Random random = new Random(1);

    public static void main(String args[]) {
        Scanner in = new Scanner(System.in);
        myId = in.nextInt();
        myTeam = in.nextInt();
        width = in.nextInt();
        height = in.nextInt();
        int tpCount = in.nextInt();
        int boxCount = in.nextInt();
        int robotCount = in.nextInt();
        int robotPerPlayer = in.nextInt();
        int[][] tps = new int[tpCount][3];
        for (int i = 0; i < tpCount; i++) {
            tps[i][0] = in.nextInt();
            tps[i][1] = in.nextInt();
            tps[i][2] = in.nextInt();
        }
        tpExit = new int[height * width][];
        for (int[] a : tps) {
            for (int[] b : tps) {
                if (a != b && a[2] == b[2]) {
                    tpExit[a[1] * width + a[0]] = new int[]{b[0], b[1]};
                }
            }
        }

        while (true) {
            grid = new char[height][];
            for (int y = 0; y < height; y++) {
                grid[y] = in.next().toCharArray();
            }
            blocked = new boolean[height][width];
            List<int[]> mine = new ArrayList<>();
            List<int[]> friends = new ArrayList<>();
            for (int i = 0; i < robotCount; i++) {
                int id = in.nextInt(), x = in.nextInt(), y = in.nextInt();
                int owner = in.nextInt(), team = in.nextInt(), init = in.nextInt();
                blocked[y][x] = true;
                if (owner == myId) {
                    mine.add(new int[]{x, y});
                } else if (team == myTeam) {
                    friends.add(new int[]{x, y});
                }
            }
            for (int i = 0; i < boxCount; i++) {
                int x = in.nextInt(), y = in.nextInt();
                blocked[y][x] = true;
            }

            List<int[]> team = new ArrayList<>(mine);
            team.addAll(friends);
            int[][][] distances = new int[team.size()][][];
            for (int i = 0; i < team.size(); i++) {
                distances[i] = bfs(team.get(i)[0], team.get(i)[1], null);
            }

            computeValues();
            boolean[][] claimed = new boolean[height][width];
            for (int r = 0; r < mine.size(); r++) {
                System.out.println(play(r, mine.get(r), distances, claimed));
            }
        }
    }

    static double[][] values;

    static double weight(int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) {
            return 0;
        }
        char c = grid[y][x];
        if (c == 'x' || c == (char) ('0' + myTeam)) {
            return 0;
        }
        return c == '.' ? 1 : 1 + ENEMY_BONUS;
    }

    static void computeValues() {
        values = new double[height][width];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double v = weight(x, y);
                for (int dy = -CLUSTER_RADIUS; dy <= CLUSTER_RADIUS; dy++) {
                    for (int dx = -CLUSTER_RADIUS; dx <= CLUSTER_RADIUS; dx++) {
                        int d = Math.abs(dx) + Math.abs(dy);
                        if (d > 0 && d <= CLUSTER_RADIUS) {
                            v += weight(x + dx, y + dy) * 0.3 / d;
                        }
                    }
                }
                values[y][x] = v;
            }
        }
    }

    static String play(int index, int[] robot, int[][][] distances, boolean[][] claimed) {
        if (random.nextDouble() < RANDOM_MOVE_RATE) {
            return "MOVE " + DIRS[random.nextInt(4)];
        }
        int[][] dist = distances[index];
        int bestX = -1, bestY = -1;
        double bestValue = -1;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                char c = grid[y][x];
                if (c == 'x' || c == (char) ('0' + myTeam) || dist[y][x] <= 0 || claimed[y][x]) {
                    continue;
                }
                if (COORDINATE && closerFriend(index, x, y, distances)) {
                    continue;
                }
                double value = values[y][x] / (dist[y][x] + 0.5);
                if (value > bestValue) {
                    bestValue = value;
                    bestX = x;
                    bestY = y;
                }
            }
        }
        if (bestX < 0) {
            return "MOVE " + DIRS[random.nextInt(4)];
        }
        claimed[bestY][bestX] = true;
        return firstStep(robot[0], robot[1], bestX, bestY, dist);
    }

    static boolean closerFriend(int index, int x, int y, int[][][] distances) {
        for (int i = 0; i < distances.length; i++) {
            int d = distances[i][y][x];
            if (i != index && d > 0 && (d < distances[index][y][x]
                    || d == distances[index][y][x] && i < index)) {
                return true;
            }
        }
        return false;
    }

    /** Distance from (sx, sy) to every square, -1 if unreachable. Robots and boxes are obstacles. */
    static int[][] bfs(int sx, int sy, int[][] parent) {
        int[][] dist = new int[height][width];
        for (int[] row : dist) {
            java.util.Arrays.fill(row, -1);
        }
        dist[sy][sx] = 0;
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        queue.add(new int[]{sx, sy});
        while (!queue.isEmpty()) {
            int[] p = queue.poll();
            List<int[]> next = new ArrayList<>();
            for (int d = 0; d < 4; d++) {
                next.add(new int[]{p[0] + DX[d], p[1] + DY[d]});
            }
            int[] exit = tpExit[p[1] * width + p[0]];
            if (USE_TELEPORTS && exit != null) {
                next.add(exit);
            }
            for (int[] n : next) {
                int x = n[0], y = n[1];
                if (x < 0 || y < 0 || x >= width || y >= height || dist[y][x] >= 0
                        || grid[y][x] == 'x' || blocked[y][x]) {
                    continue;
                }
                dist[y][x] = dist[p[1]][p[0]] + 1;
                queue.add(n);
            }
        }
        return dist;
    }

    /** Walk back from the target along decreasing distances to find the first action. */
    static String firstStep(int sx, int sy, int tx, int ty, int[][] dist) {
        int x = tx, y = ty;
        while (dist[y][x] > 1) {
            boolean found = false;
            for (int d = 0; d < 4 && !found; d++) {
                int px = x - DX[d], py = y - DY[d];
                if (px >= 0 && py >= 0 && px < width && py < height && dist[py][px] == dist[y][x] - 1) {
                    x = px;
                    y = py;
                    found = true;
                }
            }
            if (!found) {
                // reached through a teleport: find the portal leading here
                for (int py = 0; py < height && !found; py++) {
                    for (int px = 0; px < width && !found; px++) {
                        int[] exit = tpExit[py * width + px];
                        if (exit != null && exit[0] == x && exit[1] == y && dist[py][px] == dist[y][x] - 1) {
                            x = px;
                            y = py;
                            found = true;
                        }
                    }
                }
            }
            if (!found) {
                return "MOVE " + tx + " " + ty;
            }
        }
        for (int d = 0; d < 4; d++) {
            if (sx + DX[d] == x && sy + DY[d] == y) {
                return "MOVE " + DIRS[d];
            }
        }
        return "TELEPORT";
    }
}
