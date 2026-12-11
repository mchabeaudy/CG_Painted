import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Scanner;

/**
 * Temporary boss of league 1 (the same greedy bot in every league until the real
 * league bosses are written).
 * Each robot walks towards the most valuable square nearby (neutral, opponent paint, bombs),
 * avoiding the targets of its teammates, and shoots an enemy in line when it can. A robot that
 * did not manage to move takes a random step to get out of conflicts.
 */
class Player {

    /** League of this boss: SHOOT is only available from league 3. */
    static final int LEAGUE = 1;
    static final int SHOOT_RANGE = 4;
    /** Extra value of a square painted by the opponent (stealing it is a 2 points swing). */
    static final double ENEMY_BONUS = 1.0;
    static final double BOMB_BONUS = 6.0;
    /** The squares around a target add to its value, to head for areas with a lot to paint. */
    static final int CLUSTER_RADIUS = 2;

    static final int[] DX = {-1, 1, 0, 0};
    static final int[] DY = {0, 0, -1, 1};
    static final String[] DIRS = {"LEFT", "RIGHT", "UP", "DOWN"};

    static int width, height;
    static char[][] grid;
    static int[][] portalExit;
    static boolean[][] bomb;
    static final Random random = new Random(7);
    /** Square of each robot when it last asked to move, by robot id. */
    static final Map<Integer, Integer> lastMoveFrom = new HashMap<>();

    public static void main(String[] args) {
        Scanner in = new Scanner(System.in);
        in.nextInt(); // my id
        width = in.nextInt();
        height = in.nextInt();
        in.nextInt(); // robots per player
        int portalCount = in.nextInt();
        portalExit = new int[width * height][];
        for (int i = 0; i < portalCount; i++) {
            int x = in.nextInt(), y = in.nextInt(), linkedX = in.nextInt(), linkedY = in.nextInt();
            portalExit[y * width + x] = new int[]{linkedX, linkedY};
        }

        while (true) {
            in.nextInt(); // turn
            in.nextInt(); // my score
            in.nextInt(); // opponent score
            grid = new char[height][];
            for (int y = 0; y < height; y++) {
                grid[y] = in.next().toCharArray();
            }
            int robotCount = in.nextInt();
            List<int[]> mine = new ArrayList<>();
            List<int[]> enemies = new ArrayList<>();
            int[][] robotAt = new int[height][width];
            for (int[] row : robotAt) {
                Arrays.fill(row, -1);
            }
            for (int i = 0; i < robotCount; i++) {
                int[] robot = {in.nextInt(), in.nextInt(), in.nextInt(), in.nextInt(), in.nextInt(), in.nextInt()};
                robotAt[robot[3]][robot[2]] = robot[1];
                (robot[1] == 0 ? mine : enemies).add(robot);
            }
            bomb = new boolean[height][width];
            int bombCount = in.nextInt();
            for (int i = 0; i < bombCount; i++) {
                int x = in.nextInt(), y = in.nextInt();
                bomb[y][x] = true;
            }

            double[][] values = values();
            int[][][] distances = new int[mine.size()][][];
            for (int i = 0; i < mine.size(); i++) {
                distances[i] = bfs(mine.get(i)[2], mine.get(i)[3]);
            }
            boolean[][] claimed = new boolean[height][width];
            for (int i = 0; i < mine.size(); i++) {
                int[] robot = mine.get(i);
                String shot = LEAGUE >= 3 && robot[5] == 0 ? shot(robot, robotAt, enemies) : null;
                if (shot != null) {
                    lastMoveFrom.remove(robot[0]);
                }
                System.out.println(shot != null ? shot : move(i, robot, distances, values, claimed));
            }
        }
    }

    /** SHOOT towards an enemy robot in line and in range that is not already stunned, or null. */
    static String shot(int[] robot, int[][] robotAt, List<int[]> enemies) {
        for (int d = 0; d < 4; d++) {
            for (int i = 1; i <= SHOOT_RANGE; i++) {
                int x = robot[2] + DX[d] * i, y = robot[3] + DY[d] * i;
                if (!walkable(x, y)) {
                    break;
                }
                if (robotAt[y][x] >= 0) {
                    if (robotAt[y][x] == 1 && stunOf(enemies, x, y) == 0) {
                        return "SHOOT " + DIRS[d];
                    }
                    break;
                }
            }
        }
        return null;
    }

    static int stunOf(List<int[]> robots, int x, int y) {
        for (int[] r : robots) {
            if (r[2] == x && r[3] == y) {
                return r[4];
            }
        }
        return 0;
    }

    /** MOVE towards the best square that no teammate is closer to, or a random step when stuck. */
    static String move(int index, int[] robot, int[][][] distances, double[][] values, boolean[][] claimed) {
        if (robot[4] > 0) {
            // stunned: the command is ignored anyway
            lastMoveFrom.remove(robot[0]);
            return "WAIT";
        }
        int square = robot[3] * width + robot[2];
        boolean stuck = Integer.valueOf(square).equals(lastMoveFrom.get(robot[0]));
        lastMoveFrom.put(robot[0], square);
        if (stuck) {
            return "MOVE " + DIRS[random.nextInt(4)];
        }
        int[][] dist = distances[index];
        int bestX = -1, bestY = -1;
        double bestValue = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (dist[y][x] <= 0 || claimed[y][x] || weight(x, y) == 0 || closerTeammate(index, x, y, distances)) {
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
            lastMoveFrom.remove(robot[0]);
            return "WAIT";
        }
        claimed[bestY][bestX] = true;
        return "MOVE " + bestX + " " + bestY;
    }

    static boolean closerTeammate(int index, int x, int y, int[][][] distances) {
        for (int i = 0; i < distances.length; i++) {
            int d = distances[i][y][x];
            if (i != index && d >= 0 && (d < distances[index][y][x] || d == distances[index][y][x] && i < index)) {
                return true;
            }
        }
        return false;
    }

    static boolean walkable(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height && grid[y][x] != '#';
    }

    /** Value of painting one square. */
    static double weight(int x, int y) {
        if (!walkable(x, y)) {
            return 0;
        }
        double bonus = bomb[y][x] ? BOMB_BONUS : 0;
        switch (grid[y][x]) {
            case '.':
                return 1 + bonus;
            case '1':
                return 1 + ENEMY_BONUS + bonus;
            default:
                return bonus;
        }
    }

    static double[][] values() {
        double[][] values = new double[height][width];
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
        return values;
    }

    /**
     * Number of turns to stand on every square, -1 if unreachable. Robots are ignored, stepping on a
     * portal lands on the linked one.
     */
    static int[][] bfs(int sx, int sy) {
        int[][] dist = new int[height][width];
        for (int[] row : dist) {
            Arrays.fill(row, -1);
        }
        dist[sy][sx] = 0;
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        queue.add(new int[]{sx, sy});
        while (!queue.isEmpty()) {
            int[] p = queue.poll();
            for (int d = 0; d < 4; d++) {
                int x = p[0] + DX[d], y = p[1] + DY[d];
                if (!walkable(x, y)) {
                    continue;
                }
                int[] exit = portalExit[y * width + x];
                int[] landing = exit != null ? exit : new int[]{x, y};
                if (dist[landing[1]][landing[0]] < 0) {
                    dist[landing[1]][landing[0]] = dist[p[1]][p[0]] + 1;
                    queue.add(landing);
                }
            }
        }
        return dist;
    }
}
