import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Scanner;

/**
 * Test bot of RefereeRobustnessTest: random commands of its role and league, in random case, with odd
 * messages (unicode, emoji, markup, quotes, too long, an emoji cut in half by the 40 character
 * limit). Arguments: league [badTurn]. On badTurn, seat 2 answers an empty line and seat 3 stops
 * answering (timeout).
 */
class Player {

    private static final String[] DIRECTIONS = {"UP", "DOWN", "LEFT", "RIGHT"};
    private static final String[] MESSAGES = {"", " hi", " été ☃", " 😀😀",
            " <b>x</b>", " \"quoted\" \\ %s {} ;", " " + "long".repeat(30), " 12 34", "   spaced   out  ",
            " " + "a".repeat(39) + "\uD83D\uDE00"};

    public static void main(String[] args) {
        int league = Integer.parseInt(args[0]);
        int badTurn = args.length > 1 ? Integer.parseInt(args[1]) : -1;
        Scanner in = new Scanner(System.in);
        int myId = in.nextInt();
        int myRole = in.nextInt();
        int width = in.nextInt();
        int height = in.nextInt();
        int k = in.nextInt();
        int portals = in.nextInt();
        for (int i = 0; i < portals * 4; i++) {
            in.nextInt();
        }
        Random random = new Random(1000 + myId);
        List<String> commands = new ArrayList<>(List.of("WAIT", "MOVE"));
        if (myRole == 1 || league >= 2) {
            commands.add("DASH");
        }
        if (myRole == 1 && league >= 2) {
            commands.add("BOMB");
            commands.add("SWAP");
        }
        while (in.hasNext()) {
            int turn = in.nextInt();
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
            if (turn == badTurn && myId == 3) {
                return;
            }
            for (int i = 0; i < k; i++) {
                if (turn == badTurn && myId == 2) {
                    System.out.println();
                    continue;
                }
                String keyword = commands.get(random.nextInt(commands.size()));
                String direction = DIRECTIONS[random.nextInt(4)];
                String command;
                switch (keyword) {
                    case "MOVE":
                        command = random.nextInt(3) == 0
                                ? "MOVE " + (random.nextInt(width + 4) - 2) + " " + (random.nextInt(height + 4) - 2)
                                : "MOVE " + direction;
                        break;
                    case "DASH":
                        command = "DASH " + direction;
                        break;
                    case "BOMB":
                        command = "BOMB " + direction + (random.nextBoolean() ? " " + (1 + random.nextInt(8)) : "");
                        break;
                    case "SWAP":
                        command = "SWAP " + (random.nextInt(4 * k + 2) - 1);
                        break;
                    default:
                        command = keyword;
                }
                if (random.nextInt(4) == 0) {
                    command = command.toLowerCase();
                }
                System.out.println(command + MESSAGES[random.nextInt(MESSAGES.length)]);
            }
        }
    }
}
