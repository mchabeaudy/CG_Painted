import java.util.Scanner;

/**
 * What a beginner writes in league 1: a robot paints its square when it is not painted by its team,
 * otherwise it goes to the nearest neutral square (Manhattan distance, MOVE x y), or to the nearest
 * opponent square when there is no neutral square left.
 */
class Player {

    public static void main(String[] args) {
        Scanner in = new Scanner(System.in);
        in.nextInt();
        int width = in.nextInt(), height = in.nextInt();
        int robotsPerPlayer = in.nextInt();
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
            for (int i = 0; i < robots; i++) {
                int id = in.nextInt(), owner = in.nextInt(), x = in.nextInt(), y = in.nextInt();
                in.nextInt();
                in.nextInt();
                if (owner != 0) {
                    continue;
                }
                if (rows[y].charAt(x) != '0') {
                    System.out.println("PAINT");
                    continue;
                }
                String best = "WAIT";
                int bestDistance = Integer.MAX_VALUE;
                for (char wanted : new char[]{'.', '1'}) {
                    for (int ty = 0; ty < height; ty++) {
                        for (int tx = 0; tx < width; tx++) {
                            int d = Math.abs(tx - x) + Math.abs(ty - y);
                            if (rows[ty].charAt(tx) == wanted && d < bestDistance) {
                                bestDistance = d;
                                best = "MOVE " + tx + " " + ty;
                            }
                        }
                    }
                    if (bestDistance < Integer.MAX_VALUE) {
                        break;
                    }
                }
                System.out.println(best);
            }
            int bombs = in.nextInt();
            for (int i = 0; i < bombs * 6; i++) {
                in.next();
            }
        }
    }
}
