package com.codingame.game.map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.League;
import com.codingame.game.model.Box;
import com.codingame.game.model.Cell;
import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import com.codingame.game.model.Teleport;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GameMapTest {

    private static final int SEEDS = 500;

    private static GameMap generate(League league, long seed) {
        List<Point> spawns = league.getRobots().stream().map(r -> r.start).collect(Collectors.toList());
        // consecutive seeds give correlated first draws with java.util.Random: scramble them like the
        // large random seeds CodinGame uses
        return new GameMap(new Random(seed * 0x9E3779B97F4A7C15L + 12345), league.getWidth(), league.getHeight(), league.hasWalls(),
                league.hasSpecialElements(), spawns);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4})
    void mapsAreMirroredSoBothTeamsGetTheSameBoard(int level) {
        League league = League.of(level);
        for (long seed = 0; seed < SEEDS; seed++) {
            GameMap map = generate(league, seed);
            Cell[][] cells = map.getCells();
            assertEquals(league.getHeight(), cells.length);
            for (int y = 0; y < map.getHeight(); y++) {
                assertEquals(league.getWidth(), cells[y].length);
                for (int x = 0; x < map.getWidth(); x++) {
                    assertEquals(cells[y][x], cells[y][map.getWidth() - 1 - x], "seed " + seed + " at " + x + "," + y);
                }
            }
            Set<Point> boxes = map.getBoxes().stream().map(Box::getPosition).collect(Collectors.toSet());
            for (Point b : boxes) {
                assertTrue(boxes.contains(Point.of(map.getWidth() - 1 - b.getX(), b.getY())), "seed " + seed);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4})
    void spawnsTeleportsAndBoxesAreNeverInWalls(int level) {
        League league = League.of(level);
        for (long seed = 0; seed < SEEDS; seed++) {
            GameMap map = generate(league, seed);
            for (League.RobotSpec robot : league.getRobots()) {
                assertEquals(Cell.NEUTRAL, cell(map, robot.start), "seed " + seed);
            }
            for (Teleport tp : map.getTeleports()) {
                assertEquals(Cell.NEUTRAL, cell(map, tp.getPosition()), "seed " + seed);
                assertNotEquals(tp, tp.getPaired());
                assertEquals(tp, tp.getPaired().getPaired());
                assertEquals(tp.getGroupId(), tp.getPaired().getGroupId());
            }
            for (Box box : map.getBoxes()) {
                assertEquals(Cell.NEUTRAL, cell(map, box.getPosition()), "seed " + seed);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 3, 4})
    void mapsKeepMostOfTheBoardPlayable(int level) {
        League league = League.of(level);
        int total = 0;
        int maxAttempts = 0;
        for (long seed = 0; seed < SEEDS; seed++) {
            int free = 0;
            GameMap map = generate(league, seed);
            maxAttempts = Math.max(maxAttempts, map.getAttempts());
            for (Cell[] row : map.getCells()) {
                for (Cell c : row) {
                    free += c == Cell.WALL ? 0 : 1;
                }
            }
            assertTrue(free > league.getWidth() * league.getHeight() / 2, "seed " + seed + ": only " + free);
            total += free;
        }
        assertTrue(maxAttempts < 20, "map generation needed " + maxAttempts + " attempts");
        System.out.printf("league %d: %.1f paintable squares on average, at most %d attempts%n", level,
                (double) total / SEEDS, maxAttempts);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4})
    void everyFreeSquareCanBeReachedFromEverySpawn(int level) {
        League league = League.of(level);
        for (long seed = 0; seed < SEEDS; seed++) {
            GameMap map = generate(league, seed);
            int free = 0;
            for (Cell[] row : map.getCells()) {
                for (Cell c : row) {
                    free += c == Cell.WALL ? 0 : 1;
                }
            }
            for (League.RobotSpec robot : league.getRobots()) {
                assertEquals(free, reachable(map, robot.start), "seed " + seed + " robot " + robot.id);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 3, 4})
    void sameSeedSameMapDifferentSeedDifferentMap(int level) {
        League league = League.of(level);
        assertArrayEquals(generate(league, 42).getCells(), generate(league, 42).getCells());
        Set<String> distinct = new HashSet<>();
        for (long seed = 0; seed < 50; seed++) {
            StringBuilder sb = new StringBuilder();
            for (Cell[] row : generate(league, seed).getCells()) {
                for (Cell c : row) {
                    sb.append(c.getDisplay());
                }
            }
            distinct.add(sb.toString());
        }
        assertTrue(distinct.size() > 45, "maps should vary with the seed, got " + distinct.size());
    }

    @ParameterizedTest
    @ValueSource(ints = {3, 4})
    void specialElementsOnlyFromLeague3(int level) {
        int withTeleports = 0;
        int withBoxes = 0;
        for (long seed = 0; seed < SEEDS; seed++) {
            GameMap map = generate(League.of(level), seed);
            withTeleports += map.getTeleports().isEmpty() ? 0 : 1;
            withBoxes += map.getBoxes().isEmpty() ? 0 : 1;
            assertTrue(map.getTeleports().isEmpty() || map.getTeleports().size() == 4);
        }
        // 75% of the maps have teleports, 75% of those also have boxes
        assertTrue(withTeleports > SEEDS * 0.6 && withTeleports < SEEDS * 0.9, "teleports: " + withTeleports);
        assertTrue(withBoxes > SEEDS * 0.4 && withBoxes < SEEDS * 0.7, "boxes: " + withBoxes);
        for (long seed = 0; seed < SEEDS; seed++) {
            GameMap map = generate(League.of(2), seed);
            assertTrue(map.getTeleports().isEmpty() && map.getBoxes().isEmpty());
        }
    }

    private static Cell cell(GameMap map, Point p) {
        return map.getCells()[p.getY()][p.getX()];
    }

    /** Squares reachable on foot or through teleports. */
    private static int reachable(GameMap map, Point start) {
        Set<Point> seen = new HashSet<>();
        Deque<Point> queue = new ArrayDeque<>();
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            Point p = queue.poll();
            Set<Point> next = new HashSet<>();
            for (Direction d : Direction.values()) {
                next.add(p.add(d));
            }
            map.getTeleports().stream().filter(t -> t.getPosition().equals(p))
                    .forEach(t -> next.add(t.getPaired().getPosition()));
            for (Point n : next) {
                if (n.getX() >= 0 && n.getY() >= 0 && n.getX() < map.getWidth() && n.getY() < map.getHeight()
                        && cell(map, n) != Cell.WALL && seen.add(n)) {
                    queue.add(n);
                }
            }
        }
        return seen.size();
    }
}
