package com.codingame.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.codingame.game.action.ActionParser;
import com.codingame.game.action.ActionType;
import com.codingame.game.action.InvalidAction;
import com.codingame.game.map.GeneratedMap;
import com.codingame.game.map.MapGenerator;
import com.codingame.game.map.Symmetry;
import com.codingame.game.model.Bomb;
import com.codingame.game.model.Board;
import com.codingame.game.model.Cell;
import com.codingame.game.model.Direction;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Point;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Rules;
import java.util.Random;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Fairness between the two teams: the rules do not depend on player order. Team 0 plays random
 * commands (each robot among those of its role) and team 1 plays their mirror images (player p+1
 * mirrors player p); the whole game must then stay symmetric (board, robots, bombs), turn after
 * turn, on hundreds of maps.
 */
class TeamSymmetryTest {

    /** Keywords drawn by the random commands (repeated ones are drawn more often); MOVETO is MOVE x y. */
    private static final String[] KEYWORDS = {"WAIT", "MOVE", "MOVE", "MOVE", "MOVETO", "DASH", "BOMB", "BOMB",
            "SWAP"};

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void mirroredCommandsKeepTheGameSymmetric(int level) throws InvalidAction {
        League league = League.of(level);
        for (long seed = 0; seed < 150; seed++) {
            GeneratedMap map = MapGenerator.generate(new Random(seed), league.getMapSpec());
            GameState state = GameSetup.createState(map, league.getRobotsPerPlayer());
            Random random = new Random(seed * 31 + level);
            for (int turn = 1; turn <= Rules.MAX_TURNS; turn++) {
                for (Robot robot : state.getRobots()) {
                    if (robot.getTeam() == 0) {
                        String command = randomCommand(random, robot, level, state.getBoard(),
                                league.getRobotsPerPlayer());
                        robot.setAction(ActionParser.parse(command, level, robot.getRole()));
                        Robot image = state.getRobot(robot.getId() + league.getRobotsPerPlayer());
                        image.setAction(ActionParser.parse(mirror(command, map, league.getRobotsPerPlayer()), level, image.getRole()));
                    }
                }
                state.playTurn(turn);
                assertSymmetric(state, map, "level " + level + " seed " + seed + " turn " + turn);
            }
        }
    }

    /** A random command among those the robot may give in the league. */
    private static String randomCommand(Random random, Robot robot, int level, Board board,
            int robotsPerPlayer) {
        String keyword;
        do {
            keyword = KEYWORDS[random.nextInt(KEYWORDS.length)];
        } while (!allowed(keyword, robot, level));
        Direction direction = Direction.values()[random.nextInt(4)];
        switch (keyword) {
            case "MOVE":
            case "DASH":
                return keyword + " " + direction;
            case "MOVETO":
                return "MOVE " + random.nextInt(board.getWidth()) + " " + random.nextInt(board.getHeight());
            case "BOMB":
                return "BOMB " + direction + (random.nextBoolean() ? "" : " " + (1 + random.nextInt(6)));
            case "SWAP": // any robot: ally painters, but also ids that cannot be swapped with
                return "SWAP " + random.nextInt(Rules.PLAYER_COUNT * robotsPerPlayer);
            default:
                return keyword;
        }
    }

    private static boolean allowed(String keyword, Robot robot, int level) {
        ActionType type = ActionType.valueOf(keyword.equals("MOVETO") ? "MOVE" : keyword);
        return type.isAvailableFor(level, robot.getRole());
    }

    private static String mirror(String command, GeneratedMap map, int robotsPerPlayer) {
        String[] words = command.split(" ");
        if (words.length == 1) {
            return command;
        }
        if (words.length == 3 && words[0].equals("MOVE")) {
            Point target = map.mirror(Point.of(Integer.parseInt(words[1]), Integer.parseInt(words[2])));
            return "MOVE " + target.getX() + " " + target.getY();
        }
        if (words[0].equals("SWAP")) {
            int id = Integer.parseInt(words[1]);
            int owner = id / robotsPerPlayer;
            return "SWAP " + ((owner ^ 1) * robotsPerPlayer + id % robotsPerPlayer);
        }
        words[1] = mirror(Direction.valueOf(words[1]), map.getSymmetry()).name();
        return String.join(" ", words);
    }

    private static Direction mirror(Direction d, Symmetry symmetry) {
        return d.getDx() != 0 || symmetry == Symmetry.ROTATE_180 ? d.opposite() : d;
    }

    private static void assertSymmetric(GameState state, GeneratedMap map, String where) {
        Board board = state.getBoard();
        for (Point p : board.points()) {
            Cell cell = board.get(p);
            Cell image = board.get(map.mirror(p));
            Cell expected = cell.getOwner() < 0 ? cell : Cell.ofPlayer(cell.getOwner() ^ 1);
            assertEquals(expected, image, where + ": square " + p);
        }
        int robotsPerPlayer = state.getRobots().size() / Rules.PLAYER_COUNT;
        for (Robot robot : state.getRobots()) {
            // player p+1 mirrors player p, so robot id + robotsPerPlayer mirrors robot id
            Robot image = state.getRobot(robot.getTeam() == 0 ? robot.getId() + robotsPerPlayer
                    : robot.getId() - robotsPerPlayer);
            assertEquals(map.mirror(robot.getPosition()), image.getPosition(), where + ": robot " + robot.getId());
            assertEquals(robot.getStun(), image.getStun(), where + ": stun of robot " + robot.getId());
            assertEquals(robot.getBombCooldown(), image.getBombCooldown(), where + ": bomb cooldown " + robot.getId());
            assertEquals(robot.getDashCooldown(), image.getDashCooldown(), where + ": dash cooldown " + robot.getId());
            assertEquals(robot.getSwapCooldown(), image.getSwapCooldown(), where + ": swap cooldown " + robot.getId());
        }
        assertEquals(0, state.getBombs().size() % 2, where + ": bombs come in pairs");
        for (Bomb bomb : state.getBombs()) {
            Bomb image = state.getBombs().stream()
                    .filter(b -> b.getPosition().equals(map.mirror(bomb.getPosition()))
                            && b.getOwner() == (bomb.getOwner() ^ 1))
                    .findFirst().orElse(null);
            assertNotNull(image, where + ": no image for bomb " + bomb.toInputLine(0));
            assertEquals(mirror(bomb.getDirection(), map.getSymmetry()), image.getDirection(), where);
            assertEquals(bomb.getFuse(), image.getFuse(), where);
        }
    }
}
