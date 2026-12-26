package com.codingame.game.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.League;
import com.codingame.game.model.Point;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Map invariants promised by the statement and docs/DESIGN.md section 6, on the maps the referee
 * actually plays: {@code MapGenerator.generate(new Random(gameSeed), spec)} with plain consecutive
 * seeds and extreme seeds (MapGeneratorTest scrambles its seeds). Checked independently of the
 * generator helpers.
 */
class MapInvariantTest {

    private static final int SEEDS = 300;
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private static List<Long> seeds() {
        List<Long> seeds = new ArrayList<>();
        for (long s = 0; s < SEEDS; s++) {
            seeds.add(s);
        }
        seeds.addAll(List.of(-1L, -42L, Long.MAX_VALUE, Long.MIN_VALUE, 0x7FFF_FFFFL, 1L << 48));
        return seeds;
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void refereeMapsKeepTheirPromises(int level) {
        League league = League.of(level);
        MapSpec spec = league.getMapSpec();
        for (long seed : seeds()) {
            GeneratedMap map = MapGenerator.generate(new Random(seed), spec);
            String where = "league " + level + " seed " + seed + " " + map.getStyle() + " " + map.getWidth() + "x"
                    + map.getHeight();
            check(map, league, where);
        }
    }

    private static void check(GeneratedMap map, League league, String where) {
        int w = map.getWidth();
        int h = map.getHeight();
        MapSpec spec = league.getMapSpec();
        // size and style
        assertEquals(1, w % 2, where + ": odd width");
        assertTrue(w >= spec.minWidth && w <= spec.maxWidth, where);
        assertTrue(h >= spec.minHeight && h <= spec.maxHeight, where);
        assertTrue(spec.styles.contains(map.getStyle()), where);
        if (league.getLevel() == 1) {
            assertEquals(MapStyle.ARENA, map.getStyle(), where);
        }
        // team-symmetric walls
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                Point m = map.mirror(Point.of(x, y));
                assertEquals(map.isWall(x, y), map.isWall(m.getX(), m.getY()), where + ": symmetry at " + x + "," + y);
            }
        }
        // fully connected
        List<Point> free = new ArrayList<>();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!map.isWall(x, y)) {
                    free.add(Point.of(x, y));
                }
            }
        }
        assertFalse(free.isEmpty(), where);
        int[][] distance = distances(map, free.get(0));
        for (Point p : free) {
            assertTrue(distance[p.getY()][p.getX()] >= 0, where + ": " + p + " unreachable");
        }
        // spawns: 4 players x k robots, distinct, free, mirrored, team 0 on the left, spread over the height
        int k = league.getRobotsPerPlayer();
        List<List<Point>> spawns = map.getSpawns();
        assertEquals(4, spawns.size(), where);
        Set<Point> all = new HashSet<>();
        for (int player = 0; player < 4; player++) {
            assertEquals(k, spawns.get(player).size(), where);
            for (int i = 0; i < k; i++) {
                Point p = spawns.get(player).get(i);
                assertFalse(map.isWall(p.getX(), p.getY()), where + ": spawn on a wall " + p);
                assertTrue(all.add(p), where + ": shared spawn " + p);
                if (player % 2 == 0) {
                    assertTrue(p.getX() < w / 2, where + ": team 0 spawns on the left " + p);
                    assertEquals(map.mirror(p), spawns.get(player + 1).get(i), where + ": mirrored spawn");
                }
            }
        }
        // the walls alone may have both symmetries, but the starting squares always tell which one the map uses
        assertTrue(spawns.get(0).stream().anyMatch(p -> 2 * p.getY() != h - 1)
                || spawns.get(2).stream().anyMatch(p -> 2 * p.getY() != h - 1), where + ": ambiguous symmetry");
        for (int team = 0; team < 2; team++) {
            int min = Integer.MAX_VALUE;
            int max = Integer.MIN_VALUE;
            for (int player = team; player < 4; player += 2) {
                for (Point p : spawns.get(player)) {
                    min = Math.min(min, p.getY());
                    max = Math.max(max, p.getY());
                }
            }
            assertTrue(max - min >= h / 3, where + ": spawns of team " + team + " span " + (max - min) + " rows");
        }
        // portals: none in league 1, at most 2 pairs, mirrored ends, free, not on spawns nor on the outer ring,
        // far apart on foot
        List<Point[]> pairs = map.getPortalPairs();
        if (league.getLevel() == 1) {
            assertTrue(pairs.isEmpty(), where);
        }
        assertTrue(pairs.size() <= 2, where);
        Set<Point> portalSquares = new HashSet<>();
        for (Point[] pair : pairs) {
            assertEquals(2, pair.length, where);
            assertEquals(map.mirror(pair[0]), pair[1], where + ": portal ends are mirror images");
            assertNotEquals(pair[0], pair[1], where);
            for (Point p : pair) {
                assertFalse(map.isWall(p.getX(), p.getY()), where + ": portal on a wall " + p);
                assertFalse(all.contains(p), where + ": portal on a spawn " + p);
                assertTrue(p.getX() > 0 && p.getY() > 0 && p.getX() < w - 1 && p.getY() < h - 1,
                        where + ": portal on the outer ring " + p);
                assertTrue(portalSquares.add(p), where + ": two portals on " + p);
            }
            int walk = distances(map, pair[0])[pair[1].getY()][pair[1].getX()];
            assertTrue(walk >= (3 * w) / 5, where + ": portal ends only " + walk + " steps apart");
        }
        // bomb lanes: a straight free run at least half the board wide (min 6) and 2 runs of 5+
        int longest = 0;
        int lanes = 0;
        for (boolean horizontal : new boolean[] {true, false}) {
            int outer = horizontal ? h : w;
            int inner = horizontal ? w : h;
            for (int a = 0; a < outer; a++) {
                int run = 0;
                for (int b = 0; b <= inner; b++) {
                    boolean wall = b == inner || (horizontal ? map.isWall(b, a) : map.isWall(a, b));
                    if (wall) {
                        lanes += run >= 5 ? 1 : 0;
                        run = 0;
                    } else {
                        run++;
                        longest = Math.max(longest, run);
                    }
                }
            }
        }
        assertTrue(longest >= Math.max(6, (w + 1) / 2), where + ": longest lane " + longest);
        assertTrue(lanes >= 2, where + ": lanes " + lanes);
    }

    /** Walking distances from a square, -1 when unreachable. */
    private static int[][] distances(GeneratedMap map, Point from) {
        int[][] d = new int[map.getHeight()][map.getWidth()];
        for (int[] row : d) {
            java.util.Arrays.fill(row, -1);
        }
        ArrayDeque<Point> queue = new ArrayDeque<>();
        d[from.getY()][from.getX()] = 0;
        queue.add(from);
        while (!queue.isEmpty()) {
            Point p = queue.poll();
            for (int[] s : STEPS) {
                int x = p.getX() + s[0];
                int y = p.getY() + s[1];
                if (x >= 0 && y >= 0 && x < map.getWidth() && y < map.getHeight() && !map.isWall(x, y) && d[y][x] < 0) {
                    d[y][x] = d[p.getY()][p.getX()] + 1;
                    queue.add(Point.of(x, y));
                }
            }
        }
        return d;
    }
}
