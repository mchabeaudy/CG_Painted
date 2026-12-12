import java.util.Random;
import java.util.Scanner;

/** Random moves, and PAINT one turn out of three. */
class Player {

    public static void main(String[] args) {
        Scanner in = new Scanner(System.in);
        Random random = new Random(3);
        String[] dirs = {"LEFT", "RIGHT", "UP", "DOWN"};
        in.nextInt();
        in.nextInt();
        int height = in.nextInt();
        int k = in.nextInt();
        int portals = in.nextInt();
        for (int i = 0; i < portals * 4; i++) {
            in.nextInt();
        }
        while (true) {
            in.nextInt();
            in.nextInt();
            in.nextInt();
            for (int y = 0; y < height; y++) {
                in.next();
            }
            int robots = in.nextInt();
            for (int i = 0; i < robots * 6; i++) {
                in.nextInt();
            }
            int bombs = in.nextInt();
            for (int i = 0; i < bombs * 6; i++) {
                in.next();
            }
            for (int i = 0; i < k; i++) {
                System.out.println(random.nextInt(3) == 0 ? "PAINT" : "MOVE " + dirs[random.nextInt(4)]);
            }
        }
    }
}
