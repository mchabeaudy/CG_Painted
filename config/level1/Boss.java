import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Random;
import java.util.Scanner;

/**
 * Boss of league 1.
 *
 * Each robot walks to the nearest neutral square (breadth-first search), but it is a bit
 * distracted: now and then it takes a random step instead. It never plans captures on purpose.
 */
class Player {

    /** Probability of a random step instead of the planned one. */
    static final double NOISE = 0.2;

    static final int[] DX = {-1, 1, 0, 0};
    static final int[] DY = {0, 0, -1, 1};
    static final String[] DIRS = {"LEFT", "RIGHT", "UP", "DOWN"};

    static int width, height;
    static char[][] grid;
    static int[][] portalExit;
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
            in.nextInt(); // my score
            in.nextInt(); // opponent score
            grid = new char[height][];
            for (int y = 0; y < height; y++) {
                grid[y] = in.next().toCharArray();
            }
            int robotCount = in.nextInt();
            int[][] mine = new int[robotsPerPlayer][];
            int count = 0;
            for (int i = 0; i < robotCount; i++) {
                int[] robot = {in.nextInt(), in.nextInt(), in.nextInt(), in.nextInt(), in.nextInt(), in.nextInt()};
                if (robot[1] == 0) {
                    mine[count++] = robot;
                }
            }
            int bombCount = in.nextInt();
            for (int i = 0; i < bombCount * 2; i++) {
                in.nextInt();
            }
            boolean[][] targeted = new boolean[height][width];
            for (int[] robot : mine) {
                System.out.println(command(robot[2], robot[3], targeted));
            }
        }
    }

    static String command(int x, int y, boolean[][] targeted) {
        if (random.nextDouble() < NOISE) {
            return "MOVE " + DIRS[random.nextInt(4)];
        }
        // breadth-first search to the nearest neutral square no teammate is heading to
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
                if (grid[ny][nx] == '.' && !targeted[ny][nx]) {
                    targeted[ny][nx] = true;
                    return "MOVE " + DIRS[firstDir[ny][nx]];
                }
                queue.add(new int[]{nx, ny});
            }
        }
        return "MOVE " + DIRS[random.nextInt(4)];
    }
}
