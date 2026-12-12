package com.codingame.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.codingame.game.action.ActionParser;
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
 * commands and team 1 plays their mirror images (player p+1 mirrors player p); the whole game must
 * then stay symmetric (board, robots, bombs), turn after turn, on hundreds of maps.
 */
class TeamSymmetryTest {

    private static final String[] KEYWORDS = {"WAIT", "PAINT", "MOVE", "MOVE", "MOVE", "MOVETO", "BOMB", "BOMB"};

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
                        String command = randomCommand(random, league, state.getBoard());
                        robot.setAction(ActionParser.parse(command, level));
                        Robot image = state.getRobot(robot.getId() + league.getRobotsPerPlayer());
                        image.setAction(ActionParser.parse(mirror(command, map), level));
                    }
                }
                state.playTurn(turn);
                assertSymmetric(state, map, "level " + level + " seed " + seed + " turn " + turn);
            }
        }
    }

    private static String randomCommand(Random random, League league, Board board) {
        String keyword = KEYWORDS[random.nextInt(league.hasBombs() ? KEYWORDS.length : KEYWORDS.length - 2)];
        Direction direction = Direction.values()[random.nextInt(4)];
        switch (keyword) {
            case "MOVE":
                return "MOVE " + direction;
            case "MOVETO":
                return "MOVE " + random.nextInt(board.getWidth()) + " " + random.nextInt(board.getHeight());
            case "BOMB":
                return "BOMB " + direction + (random.nextBoolean() ? "" : " " + (1 + random.nextInt(6)));
            default:
                return keyword;
        }
    }

    private static String mirror(String command, GeneratedMap map) {
        String[] words = command.split(" ");
        if (words.length == 1) {
            return command;
        }
        if (words.length == 3 && words[0].equals("MOVE")) {
            Point target = map.mirror(Point.of(Integer.parseInt(words[1]), Integer.parseInt(words[2])));
            return "MOVE " + target.getX() + " " + target.getY();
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
        for (Robot robot : state.getRobots()) {
            Robot image = state.getRobot(robot.getOwner() % 2 == 0 ? robot.getId() + robotsPerPlayer(state)
                    : robot.getId() - robotsPerPlayer(state));
            assertEquals(map.mirror(robot.getPosition()), image.getPosition(), where + ": robot " + robot.getId());
            assertEquals(robot.getStun(), image.getStun(), where + ": stun of robot " + robot.getId());
            assertEquals(robot.getCooldown(), image.getCooldown(), where + ": cooldown of robot " + robot.getId());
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

    private static int robotsPerPlayer(GameState state) {
        return state.getRobots().size() / Rules.PLAYER_COUNT;
    }
}
