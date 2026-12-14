package com.codingame.game.model;

import com.codingame.game.action.Action;
import com.codingame.game.action.ActionParser;
import com.codingame.game.action.InvalidAction;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds game states from ascii maps for the tests.
 *
 * <pre>
 * '#' wall, '.' neutral, '0' to '3' painted by player 0 to 3, 'P' portal (linked two by two in
 * reading order), robots (standing on neutral squares):
 *   'a' 'b' 'c'  robots 0, 1, 2  of player 0 (team 0, painter)
 *   'A' 'B' 'C'  robots 3, 4, 5  of player 1 (team 1, painter)
 *   'd' 'e' 'f'  robots 6, 7, 8  of player 2 (team 0, attacker, ally of player 0)
 *   'D' 'E' 'F'  robots 9, 10, 11 of player 3 (team 1, attacker, ally of player 1)
 * </pre>
 */
final class Boards {

    static final int ROBOTS_PER_PLAYER = 3;
    /** Every command is available in the last league. */
    private static final int LAST_LEAGUE = 3;

    private Boards() {
    }

    /** Puts a bomb without fuse on the board (bombs are normally launched with BOMB). */
    static Bomb addBomb(GameState state, int owner, Point p, Direction direction) {
        return state.addBomb(owner, p, direction, Rules.NO_FUSE);
    }

    /** A state on a left/right mirrored map. */
    static GameState state(String... rows) {
        return state(false, rows);
    }

    /** @param halfTurn whether the map counts as symmetric by a half turn (only changes MOVE x y ties) */
    static GameState state(boolean halfTurn, String... rows) {
        int height = rows.length;
        int width = rows[0].length();
        boolean[][] walls = new boolean[height][width];
        List<Robot> robots = new ArrayList<>();
        List<Point> portalSquares = new ArrayList<>();
        Map<Point, Integer> painters = new LinkedHashMap<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                char c = rows[y].charAt(x);
                Point p = Point.of(x, y);
                walls[y][x] = c == '#';
                int player = -1;
                int index = 0;
                if (c >= '0' && c <= '3') {
                    painters.put(p, c - '0');
                } else if (c == 'P') {
                    portalSquares.add(p);
                } else if (c >= 'a' && c <= 'c') {
                    player = 0;
                    index = c - 'a';
                } else if (c >= 'A' && c <= 'C') {
                    player = 1;
                    index = c - 'A';
                } else if (c >= 'd' && c <= 'f') {
                    player = 2;
                    index = c - 'd';
                } else if (c >= 'D' && c <= 'F') {
                    player = 3;
                    index = c - 'D';
                }
                if (player >= 0) {
                    robots.add(new Robot(player * ROBOTS_PER_PLAYER + index, player, p,
                            Rules.team(player) == 0 ? Direction.RIGHT : Direction.LEFT));
                }
            }
        }
        List<Portal> portals = new ArrayList<>();
        for (int i = 0; i + 1 < portalSquares.size(); i += 2) {
            portals.add(new Portal(portalSquares.get(i), portalSquares.get(i + 1)));
            portals.add(new Portal(portalSquares.get(i + 1), portalSquares.get(i)));
        }
        Board board = new Board(walls);
        painters.forEach((p, player) -> board.set(p, Cell.ofPlayer(player)));
        return new GameState(board, robots, portals, halfTurn);
    }

    /** Gives a command to a robot (the others keep theirs, WAIT by default). */
    static void command(GameState state, int robotId, String command) {
        Robot robot = state.getRobot(robotId);
        robot.setAction(parse(command, robot.getRole()));
    }

    /**
     * A command as a robot of this role may give it in the last league. Parsing a command for
     * another role than the robot's checks that the engine ignores what the parser would refuse.
     */
    static Action parse(String command, Role role) {
        try {
            return ActionParser.parse(command, LAST_LEAGUE, role);
        } catch (InvalidAction e) {
            throw new IllegalArgumentException(e);
        }
    }

    /** Rows of the board with the painter of each square ('0' to '3'), robots excluded. */
    static String[] rows(GameState state) {
        Board board = state.getBoard();
        String[] rows = new String[board.getHeight()];
        for (int y = 0; y < board.getHeight(); y++) {
            StringBuilder sb = new StringBuilder();
            for (int x = 0; x < board.getWidth(); x++) {
                Cell cell = board.get(Point.of(x, y));
                sb.append(cell == Cell.WALL ? '#' : cell == Cell.NEUTRAL ? '.' : (char) ('0' + cell.getOwner()));
            }
            rows[y] = sb.toString();
        }
        return rows;
    }

    static String row(GameState state) {
        return rows(state)[0];
    }
}
