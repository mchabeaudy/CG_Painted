import java.util.Random;
import java.util.Scanner;

/** Random moves; an attacker dashes in a random direction one turn out of five. */
class Player {

    public static void main(String[] args) {
        Scanner in = new Scanner(System.in);
        Random random = new Random(3);
        String[] dirs = {"LEFT", "RIGHT", "UP", "DOWN"};
        in.nextInt();
        int myRole = in.nextInt();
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
            for (int i = 0; i < robots * 8; i++) {
                in.nextInt();
            }
            int bombs = in.nextInt();
            for (int i = 0; i < bombs * 6; i++) {
                in.next();
            }
            for (int i = 0; i < k; i++) {
                String dir = dirs[random.nextInt(4)];
                System.out.println(myRole == 1 && random.nextInt(5) == 0 ? "DASH " + dir : "MOVE " + dir);
            }
        }
    }
}
