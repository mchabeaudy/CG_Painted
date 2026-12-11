package com.codingame.game.model;

import com.codingame.game.action.Action;
import com.codingame.game.action.InvalidAction;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Builds game states from ascii maps for the tests.
 *
 * <pre>
 * '#' wall, '.' neutral, '0' / '1' painted by player 0 / 1, 'P' portal (linked two by two in
 * reading order), '*' bomb, 'a' 'b' 'c' robots 0, 1, 2 of player 0, 'A' 'B' 'C' robots 3, 4, 5 of
 * player 1 (robots stand on neutral squares).
 * </pre>
 *
 * The map symmetry is a left/right mirror and the bombs spawn from {@code new Random(SEED)}.
 */
final class Boards {

    static final long SEED = 42;
    static final int ROBOTS_PER_PLAYER = 3;

    private Boards() {
    }

    static GameState state(String... rows) {
        return state(false, rows);
    }

    static GameState state(boolean bombSpawning, String... rows) {
        int height = rows.length;
        int width = rows[0].length();
        boolean[][] walls = new boolean[height][width];
        List<Robot> robots = new ArrayList<>();
        List<Point> portalSquares = new ArrayList<>();
        List<Point> bombs = new ArrayList<>();
        List<Point> painted0 = new ArrayList<>();
        List<Point> painted1 = new ArrayList<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                char c = rows[y].charAt(x);
                Point p = Point.of(x, y);
                walls[y][x] = c == '#';
                if (c == '0') {
                    painted0.add(p);
                } else if (c == '1') {
                    painted1.add(p);
                } else if (c == 'P') {
                    portalSquares.add(p);
                } else if (c == '*') {
                    bombs.add(p);
                } else if (c >= 'a' && c <= 'c') {
                    robots.add(new Robot(c - 'a', 0, p, Direction.RIGHT));
                } else if (c >= 'A' && c <= 'C') {
                    robots.add(new Robot(ROBOTS_PER_PLAYER + c - 'A', 1, p, Direction.LEFT));
                }
            }
        }
        robots.sort((r1, r2) -> Integer.compare(r1.getId(), r2.getId()));
        List<Portal> portals = new ArrayList<>();
        for (int i = 0; i + 1 < portalSquares.size(); i += 2) {
            portals.add(new Portal(portalSquares.get(i), portalSquares.get(i + 1)));
            portals.add(new Portal(portalSquares.get(i + 1), portalSquares.get(i)));
        }
        Board board = new Board(walls);
        painted0.forEach(p -> board.set(p, Cell.PLAYER0));
        painted1.forEach(p -> board.set(p, Cell.PLAYER1));
        GameState state = new GameState(board, robots, portals, p -> Point.of(width - 1 - p.getX(), p.getY()),
                bombSpawning, new Random(SEED));
        bombs.forEach(state::addBomb);
        return state;
    }

    /** Gives a command to a robot (the others keep theirs, WAIT by default). */
    static void command(GameState state, int robotId, String command) {
        try {
            state.getRobot(robotId).setAction(Action.parse(command, 4));
        } catch (InvalidAction e) {
            throw new IllegalArgumentException(e);
        }
    }

    /** Rows of the board as seen by player 0, robots excluded. */
    static String[] rows(GameState state) {
        Board board = state.getBoard();
        String[] rows = new String[board.getHeight()];
        for (int y = 0; y < board.getHeight(); y++) {
            rows[y] = board.rowFor(0, y);
        }
        return rows;
    }
}
