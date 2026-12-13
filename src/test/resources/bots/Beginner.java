import java.util.Scanner;

/**
 * What a beginner writes in league 1. A painter goes to the nearest neutral square (Manhattan
 * distance, MOVE x y), or to the nearest opponent square when there is no neutral square left. An
 * attacker walks to the nearest enemy painter and dashes into it when it is in line, close enough.
 */
class Player {

    public static void main(String[] args) {
        Scanner in = new Scanner(System.in);
        in.nextInt();
        int myRole = in.nextInt();
        int width = in.nextInt(), height = in.nextInt();
        in.nextInt();
        int portals = in.nextInt();
        for (int i = 0; i < portals * 4; i++) {
            in.nextInt();
        }
        while (true) {
            in.nextInt();
            in.nextInt();
            in.nextInt();
            String[] rows = new String[height];
            for (int y = 0; y < height; y++) {
                rows[y] = in.next();
            }
            int robots = in.nextInt();
            int[][] r = new int[robots][8];
            for (int i = 0; i < robots; i++) {
                for (int j = 0; j < 8; j++) {
                    r[i][j] = in.nextInt();
                }
            }
            int bombs = in.nextInt();
            for (int i = 0; i < bombs * 6; i++) {
                in.next();
            }
            for (int[] me : r) {
                if (me[1] != 0) {
                    continue;
                }
                int x = me[2], y = me[3];
                String best = "WAIT";
                int bestDistance = Integer.MAX_VALUE;
                if (myRole == 0) {
                    for (char wanted : new char[]{'.', '1'}) {
                        for (int ty = 0; ty < height; ty++) {
                            for (int tx = 0; tx < width; tx++) {
                                int d = Math.abs(tx - x) + Math.abs(ty - y);
                                if (rows[ty].charAt(tx) == wanted && d > 0 && d < bestDistance) {
                                    bestDistance = d;
                                    best = "MOVE " + tx + " " + ty;
                                }
                            }
                        }
                        if (bestDistance < Integer.MAX_VALUE) {
                            break;
                        }
                    }
                } else {
                    for (int[] o : r) {
                        if (o[1] != 3) { // owner 3: the enemy with my ally's role, the enemy painter
                            continue;
                        }
                        int d = Math.abs(o[2] - x) + Math.abs(o[3] - y);
                        if (d < bestDistance) {
                            bestDistance = d;
                            boolean inLine = (o[2] == x || o[3] == y) && d <= 4;
                            String dir = o[2] < x ? "LEFT" : o[2] > x ? "RIGHT" : o[3] < y ? "UP" : "DOWN";
                            best = inLine && me[6] == 0 ? "DASH " + dir : "MOVE " + o[2] + " " + o[3];
                        }
                    }
                }
                System.out.println(best);
            }
        }
    }
}
