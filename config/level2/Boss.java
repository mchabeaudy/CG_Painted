import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Random;
import java.util.Scanner;

/**
 * Placeholder boss of league 2 (2 vs 2).
 *
 * Each robot paints its square when it is not painted by its team yet, otherwise it walks to the
 * nearest square not painted by its team (breadth-first search, squares already targeted by a
 * robot of the same player are skipped). From league 2 it launches a bomb at an enemy robot in a
 * straight line. Now and then it takes a random step instead (NOISE).
 */
class Player {

    static final int LEAGUE = 2;
    /** Probability of a random step instead of the planned action. */
    static final double NOISE = 0.0;
    /** Farthest enemy (in squares) a bomb is launched at. */
    static final int BOMB_RANGE = 6;

    static final int[] DX = {-1, 1, 0, 0};
    static final int[] DY = {0, 0, -1, 1};
    static final String[] DIRS = {"LEFT", "RIGHT", "UP", "DOWN"};

    static int width, height;
    static char[][] grid;
    static int[][] portalExit;
    static int[][] robotAt;
    static final Random random = new Random(1);

    public static void main(String[] args) {
        Scanner in = new Scanner(System.in);
        in.nextInt(); // my id
        width = in.nextInt();
        height = in.nextInt();
        int robotsPerPlayer = in.nextInt();
        int portalCount = in.nextInt();
        portalExit = new int[width * height][];
        for (int i = 0; i < portalCount; i++) {
            int x = in.nextInt(), y = in.nextInt(), linkedX = in.nextInt(), linkedY = in.nextInt();
            portalExit[y * width + x] = new int[]{linkedX, linkedY};
        }

        while (true) {
            in.nextInt(); // turn
            in.nextInt(); // my team score
            in.nextInt(); // opponent team score
            grid = new char[height][];
            for (int y = 0; y < height; y++) {
                grid[y] = in.next().toCharArray();
            }
            int robotCount = in.nextInt();
            int[][] robots = new int[robotCount][];
            robotAt = new int[height][width];
            for (int[] row : robotAt) {
                Arrays.fill(row, -1);
            }
            for (int i = 0; i < robotCount; i++) {
                robots[i] = new int[]{in.nextInt(), in.nextInt(), in.nextInt(), in.nextInt(), in.nextInt(), in.nextInt()};
                robotAt[robots[i][3]][robots[i][2]] = robots[i][1];
            }
            int bombCount = in.nextInt();
            for (int i = 0; i < bombCount; i++) {
                in.nextInt(); // id
                in.nextInt(); // owner
                in.nextInt(); // x
                in.nextInt(); // y
                in.next(); // direction
                in.nextInt(); // fuse
            }
            boolean[][] targeted = new boolean[height][width];
            for (int[] robot : robots) {
                if (robot[1] == 0) {
                    System.out.println(command(robot, targeted));
                }
            }
        }
    }

    static String command(int[] robot, boolean[][] targeted) {
        int x = robot[2], y = robot[3], stun = robot[4], cooldown = robot[5];
        if (stun > 0) {
            return "WAIT";
        }
        if (random.nextDouble() < NOISE) {
            return "MOVE " + DIRS[random.nextInt(4)];
        }
        if (LEAGUE >= 2 && cooldown == 0) {
            for (int d = 0; d < 4; d++) {
                for (int i = 1; i <= BOMB_RANGE; i++) {
                    int nx = x + DX[d] * i, ny = y + DY[d] * i;
                    if (nx < 0 || ny < 0 || nx >= width || ny >= height || grid[ny][nx] == '#') {
                        break;
                    }
                    int owner = robotAt[ny][nx];
                    if (owner >= 2 && i >= 2) {
                        return "BOMB " + DIRS[d];
                    }
                    if (owner >= 0) {
                        break;
                    }
                }
            }
        }
        if (grid[y][x] != '0') {
            return "PAINT";
        }
        // breadth-first search to the nearest square not painted by my team
        int[][] firstDir = new int[height][width];
        for (int[] row : firstDir) {
            Arrays.fill(row, -2);
        }
        firstDir[y][x] = -1;
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        queue.add(new int[]{x, y});
        while (!queue.isEmpty()) {
            int[] p = queue.poll();
            for (int d = 0; d < 4; d++) {
                int nx = p[0] + DX[d], ny = p[1] + DY[d];
                if (nx < 0 || ny < 0 || nx >= width || ny >= height || grid[ny][nx] == '#') {
                    continue;
                }
                int[] exit = portalExit[ny * width + nx];
                if (exit != null) {
                    nx = exit[0];
                    ny = exit[1];
                }
                if (firstDir[ny][nx] != -2) {
                    continue;
                }
                firstDir[ny][nx] = firstDir[p[1]][p[0]] == -1 ? d : firstDir[p[1]][p[0]];
                if (grid[ny][nx] != '0' && !targeted[ny][nx] && robotAt[ny][nx] < 0) {
                    targeted[ny][nx] = true;
                    return "MOVE " + DIRS[firstDir[ny][nx]];
                }
                queue.add(new int[]{nx, ny});
            }
        }
        return "MOVE " + DIRS[random.nextInt(4)];
    }
}
