package com.codingame.game.map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.League;
import com.codingame.game.RealTime;
import com.codingame.game.model.Point;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Checks every guarantee of {@link GeneratedMap} on many seeds for each league spec. The checks are
 * written independently of the generator helpers.
 */
class MapGeneratorTest {

    private static final int SEEDS = 1000;

    static final MapSpec L1 = League.of(1).getMapSpec();
    static final MapSpec L2 = League.of(2).getMapSpec();
    static final MapSpec L3 = League.of(3).getMapSpec();

    static Stream<Arguments> specs() {
        return Stream.of(Arguments.of("L1", L1), Arguments.of("L2", L2), Arguments.of("L3", L3));
    }

    /** Spawns of a team: players 0 and 2 for team 0, 1 and 3 for team 1. */
    private static List<Point> team(GeneratedMap map, int team) {
        List<Point> spawns = new ArrayList<>(map.getSpawns().get(team));
        spawns.addAll(map.getSpawns().get(team + 2));
        return spawns;
    }

    /** Consecutive seeds give correlated first draws with java.util.Random: scramble them. */
    static GeneratedMap generate(MapSpec spec, long seed) {
        return MapGenerator.generate(new Random(seed * 0x9E3779B97F4A7C15L + 12345), spec);
    }

    private static final Map<MapSpec, List<GeneratedMap>> CACHE = new HashMap<>();

    /** The maps of seeds 0 .. SEEDS-1, generated once per spec. */
    private static synchronized List<GeneratedMap> maps(MapSpec spec) {
        return CACHE.computeIfAbsent(spec, s -> {
            List<GeneratedMap> maps = new ArrayList<>();
            for (long seed = 0; seed < SEEDS; seed++) {
                maps.add(generate(s, seed));
            }
            return maps;
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void sizeAndStyleFollowTheSpec(String name, MapSpec spec) {
        for (GeneratedMap map : maps(spec)) {
            assertEquals(1, map.getWidth() % 2, "odd width");
            assertTrue(map.getWidth() >= spec.minWidth && map.getWidth() <= spec.maxWidth);
            assertTrue(map.getHeight() >= spec.minHeight && map.getHeight() <= spec.maxHeight);
            assertTrue(spec.styles.contains(map.getStyle()));
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void wallsAreSymmetric(String name, MapSpec spec) {
        for (GeneratedMap map : maps(spec)) {
            for (int y = 0; y < map.getHeight(); y++) {
                for (int x = 0; x < map.getWidth(); x++) {
                    Point m = map.mirror(Point.of(x, y));
                    assertEquals(map.isWall(x, y), map.isWall(m.getX(), m.getY()), ascii(map));
                }
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void everyFreeSquareIsReachable(String name, MapSpec spec) {
        for (GeneratedMap map : maps(spec)) {
            Point start = map.getSpawns().get(0).get(0);
            int[][] dist = bfs(map, List.of(start));
            for (int y = 0; y < map.getHeight(); y++) {
                for (int x = 0; x < map.getWidth(); x++) {
                    assertTrue(map.isWall(x, y) || dist[y][x] >= 0, "unreachable " + x + " " + y + "\n" + ascii(map));
                }
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void wallDensityIsInRange(String name, MapSpec spec) {
        for (GeneratedMap map : maps(spec)) {
            double density = density(map);
            if (spec == L1) {
                assertTrue(density >= 0.05 && density <= 0.20, density + "\n" + ascii(map));
            } else {
                assertTrue(density >= 0.08 && density <= 0.35, density + "\n" + ascii(map));
            }
            if (map.getStyle() == MapStyle.ARENA) {
                assertTrue(density <= 0.20, density + "\n" + ascii(map));
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void noLongDeadEnds(String name, MapSpec spec) {
        for (GeneratedMap map : maps(spec)) {
            for (int y = 0; y < map.getHeight(); y++) {
                for (int x = 0; x < map.getWidth(); x++) {
                    if (!map.isWall(x, y) && freeNeighbours(map, x, y) == 1) {
                        assertTrue(deadEndLength(map, x, y) <= 3, "dead end at " + x + " " + y + "\n" + ascii(map));
                    }
                }
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void spawnsAreValidAndMirrored(String name, MapSpec spec) {
        for (GeneratedMap map : maps(spec)) {
            assertEquals(4, map.getSpawns().size());
            for (int player = 0; player < 4; player++) {
                assertEquals(spec.robotsPerPlayer, map.getSpawns().get(player).size());
            }
            Set<Point> all = new HashSet<>();
            map.getSpawns().forEach(all::addAll);
            assertEquals(4 * spec.robotsPerPlayer, all.size(), "distinct spawns");
            for (int player : new int[] {0, 2}) {
                List<Point> mine = map.getSpawns().get(player);
                List<Point> theirs = map.getSpawns().get(player + 1);
                for (int i = 0; i < mine.size(); i++) {
                    Point p = mine.get(i);
                    assertFalse(map.isWall(p.getX(), p.getY()));
                    assertTrue(p.getX() < map.getWidth() / 3, "left third: " + p);
                    assertTrue(freeNeighbours(map, p.getX(), p.getY()) >= 2, "room around " + p);
                    assertEquals(map.mirror(p), theirs.get(i), "spawn of player " + (player + 1) + " = mirror image");
                }
            }
            List<Point> mine = team(map, 0);
            int minY = mine.stream().mapToInt(Point::getY).min().getAsInt();
            int maxY = mine.stream().mapToInt(Point::getY).max().getAsInt();
            assertTrue(maxY - minY >= map.getHeight() / 3, "spread vertically\n" + ascii(map));
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void opponentsStartFarApart(String name, MapSpec spec) {
        for (GeneratedMap map : maps(spec)) {
            int[][] dist = bfs(map, team(map, 1));
            for (Point p : team(map, 0)) {
                assertTrue(dist[p.getY()][p.getX()] >= map.getWidth() / 2, "too close\n" + ascii(map));
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void portalsAreValid(String name, MapSpec spec) {
        int withPortals = 0;
        for (GeneratedMap map : maps(spec)) {
            List<Point[]> pairs = map.getPortalPairs();
            if (!spec.portals) {
                assertTrue(pairs.isEmpty());
                continue;
            }
            assertTrue(pairs.size() <= 2);
            withPortals += pairs.isEmpty() ? 0 : 1;
            Set<Point> spawns = new HashSet<>();
            map.getSpawns().forEach(spawns::addAll);
            List<Point> all = new ArrayList<>();
            for (Point[] pair : pairs) {
                assertEquals(2, pair.length);
                assertEquals(map.mirror(pair[0]), pair[1]);
                assertNotEquals(pair[0], pair[1]);
                assertTrue(pair[0].getX() < map.getWidth() / 2);
                all.addAll(Arrays.asList(pair));
            }
            for (int i = 0; i < all.size(); i++) {
                Point p = all.get(i);
                assertFalse(map.isWall(p.getX(), p.getY()));
                assertFalse(spawns.contains(p), "portal on a spawn");
                for (int j = i + 1; j < all.size(); j++) {
                    assertTrue(p.manhattan(all.get(j)) >= 2, "adjacent portals\n" + ascii(map));
                }
            }
        }
        if (spec.portals) {
            assertTrue(withPortals > SEEDS * 0.35 && withPortals < SEEDS * 0.65, "maps with portals: " + withPortals);
        }
    }

    private static int freeRun(GeneratedMap map, Point p, int dx, int dy) {
        int n = 0;
        int x = p.getX() + dx;
        int y = p.getY() + dy;
        while (x >= 0 && y >= 0 && x < map.getWidth() && y < map.getHeight() && !map.isWall(x, y)) {
            n++;
            x += dx;
            y += dy;
        }
        return n;
    }

    /** Portals are useful for rolling bombs: a straight run into the entrance and out of the exit, inside the ring. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void portalsSuitRollingBombs(String name, MapSpec spec) {
        if (!spec.portals) {
            return;
        }
        int[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        int checked = 0;
        for (long seed = 0; seed < 500; seed++) {
            GeneratedMap map = generate(spec, seed);
            for (Point[] pair : map.getPortalPairs()) {
                checked++;
                Point p = pair[0];
                Point m = pair[1];
                assertEquals(map.mirror(p), m);
                for (Point q : pair) {
                    assertTrue(q.getX() > 0 && q.getY() > 0 && q.getX() < map.getWidth() - 1
                            && q.getY() < map.getHeight() - 1, "portal on the outer ring " + q + "\n" + ascii(map));
                }
                boolean ok = false;
                for (int[] d : dirs) {
                    ok |= freeRun(map, p, -d[0], -d[1]) >= 3 && freeRun(map, m, d[0], d[1]) >= 3;
                }
                assertTrue(ok, "no bomb line through the portal " + p + "\n" + ascii(map));
            }
        }
        assertTrue(checked > 100);
    }

    /** Sanity check of the spawn mirroring: both teams own as many squares by Voronoi split. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void voronoiSplitIsFair(String name, MapSpec spec) {
        for (GeneratedMap map : maps(spec)) {
            int[][] d0 = bfs(map, team(map, 0));
            int[][] d1 = bfs(map, team(map, 1));
            int closer0 = 0;
            int closer1 = 0;
            for (int y = 0; y < map.getHeight(); y++) {
                for (int x = 0; x < map.getWidth(); x++) {
                    if (!map.isWall(x, y)) {
                        closer0 += d0[y][x] < d1[y][x] ? 1 : 0;
                        closer1 += d1[y][x] < d0[y][x] ? 1 : 0;
                    }
                }
            }
            assertEquals(closer0, closer1, ascii(map));
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void alliesStartApartButOnTheSameSide(String name, MapSpec spec) {
        for (GeneratedMap map : maps(spec)) {
            List<Point> team = team(map, 0);
            for (int i = 0; i < team.size(); i++) {
                int[][] dist = bfs(map, List.of(team.get(i)));
                for (int j = i + 1; j < team.size(); j++) {
                    Point q = team.get(j);
                    assertTrue(dist[q.getY()][q.getX()] >= 3, "allies too close\n" + ascii(map));
                }
            }
            // each team is entirely in its own half (by the walking distance to the nearest enemy)
            for (Point p : team) {
                assertTrue(p.getX() < map.getWidth() / 3, "team 0 in the left third");
            }
        }
    }

    /** Every map has straight lanes for bombs: one at least half the board wide, and several of 5+. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void everyMapHasBombLanes(String name, MapSpec spec) {
        for (GeneratedMap map : maps(spec)) {
            int longest = longestRun(map);
            assertTrue(longest >= Math.max(6, (map.getWidth() + 1) / 2), "longest lane " + longest + "\n" + ascii(map));
            assertTrue(runs(map, 5) >= 2, "lanes of 5+: " + runs(map, 5) + "\n" + ascii(map));
        }
    }

    /** Some maps have a lane across (nearly) the whole width or height. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void someMapsHaveVeryLongLanes(String name, MapSpec spec) {
        int veryLong = 0;
        for (GeneratedMap map : maps(spec)) {
            int longest = longestRun(map);
            veryLong += longest >= map.getWidth() - 2 || longest >= map.getHeight() - 2 ? 1 : 0;
        }
        assertTrue(veryLong >= SEEDS * 0.25, "maps with a very long lane: " + veryLong);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void generatorNeverFallsBackToAnEmptyBoard(String name, MapSpec spec) {
        int before = MapGenerator.fallbackCount();
        for (long seed = 0; seed < 500; seed++) {
            generate(spec, seed);
        }
        assertEquals(before, MapGenerator.fallbackCount(), "empty board fallbacks");
    }

    /** The smallest boards of every league still get real styles. */
    @Test
    void smallBoardsKeepTheirStyle() {
        int before = MapGenerator.fallbackCount();
        for (MapStyle style : MapStyle.values()) {
            for (Symmetry symmetry : Symmetry.values()) {
                for (MapSpec spec : List.of(L1, L2, L3)) {
                    for (int seed = 0; seed < 60; seed++) {
                        GeneratedMap map = MapGenerator.generate(new Random(seed), spec, spec.minWidth,
                                spec.minHeight, style, symmetry);
                        assertEquals(style, map.getStyle());
                    }
                }
            }
        }
        assertEquals(before, MapGenerator.fallbackCount(), "empty board fallbacks");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void sameSeedSameMap(String name, MapSpec spec) {
        for (long seed = 0; seed < 200; seed++) {
            GeneratedMap a = generate(spec, seed);
            GeneratedMap b = generate(spec, seed);
            assertEquals(ascii(a), ascii(b));
            assertArrayEquals(a.getWalls(), b.getWalls());
            assertEquals(a.getStyle(), b.getStyle());
            assertEquals(a.getSymmetry(), b.getSymmetry());
            assertEquals(a.getSpawns(), b.getSpawns());
            assertEquals(a.getPortalPairs().size(), b.getPortalPairs().size());
            for (int i = 0; i < a.getPortalPairs().size(); i++) {
                assertArrayEquals(a.getPortalPairs().get(i), b.getPortalPairs().get(i));
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("specs")
    void mapsAreVaried(String name, MapSpec spec) {
        List<GeneratedMap> maps = maps(spec);
        Set<String> distinct = new HashSet<>();
        Map<MapStyle, Integer> styles = new EnumMap<>(MapStyle.class);
        int mirrored = 0;
        for (GeneratedMap map : maps) {
            distinct.add(ascii(map));
            styles.merge(map.getStyle(), 1, Integer::sum);
            mirrored += map.getSymmetry() == Symmetry.MIRROR_X ? 1 : 0;
        }
        assertTrue(distinct.size() >= SEEDS * 0.99, "distinct maps: " + distinct.size());
        assertTrue(mirrored > SEEDS * 0.35 && mirrored < SEEDS * 0.65, "mirrored: " + mirrored);
        double expected = SEEDS / (double) spec.styles.size();
        for (MapStyle style : spec.styles) {
            int count = styles.getOrDefault(style, 0);
            assertTrue(count > expected * 0.75 && count < expected * 1.25, style + ": " + count);
        }
    }

    /** Every style with both symmetries on the biggest boards. */
    @Test
    void everyStyleAndSymmetryWorks() {
        for (MapStyle style : MapStyle.values()) {
            for (Symmetry symmetry : Symmetry.values()) {
                for (int seed = 0; seed < 100; seed++) {
                    GeneratedMap map = MapGenerator.generate(new Random(seed), L3, L3.maxWidth, L3.maxHeight,
                            style, symmetry);
                    assertEquals(style, map.getStyle());
                    assertEquals(symmetry, map.getSymmetry());
                    assertEquals(2, map.getSpawns().get(0).size());
                }
            }
        }
    }

    @Test
    void generationIsFast() {
        RealTime.assumeEnabled();
        for (int seed = 0; seed < 200; seed++) {
            generate(L3, seed); // warm up
        }
        long start = System.nanoTime();
        int count = 1000;
        for (int seed = 0; seed < count; seed++) {
            generate(L3, 10_000 + seed);
        }
        double ms = (System.nanoTime() - start) / 1e6 / count;
        assertTrue(ms < 20, "average generation time " + ms + " ms");
    }

    // ---------------------------------------------------------------- independent helpers

    private static final int[][] DIRS = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    static int[][] bfs(GeneratedMap map, List<Point> sources) {
        int[][] dist = new int[map.getHeight()][map.getWidth()];
        for (int[] row : dist) {
            Arrays.fill(row, -1);
        }
        ArrayDeque<Point> queue = new ArrayDeque<>();
        for (Point s : sources) {
            dist[s.getY()][s.getX()] = 0;
            queue.add(s);
        }
        while (!queue.isEmpty()) {
            Point p = queue.poll();
            for (int[] d : DIRS) {
                int x = p.getX() + d[0];
                int y = p.getY() + d[1];
                if (free(map, x, y) && dist[y][x] < 0) {
                    dist[y][x] = dist[p.getY()][p.getX()] + 1;
                    queue.add(Point.of(x, y));
                }
            }
        }
        return dist;
    }

    private static int longestRun(GeneratedMap map) {
        int best = 0;
        for (int[] d : new int[][] {{1, 0}, {0, 1}}) {
            for (int y = 0; y < map.getHeight(); y++) {
                for (int x = 0; x < map.getWidth(); x++) {
                    if (free(map, x, y) && !free(map, x - d[0], y - d[1])) {
                        int len = 0;
                        while (free(map, x + len * d[0], y + len * d[1])) {
                            len++;
                        }
                        best = Math.max(best, len);
                    }
                }
            }
        }
        return best;
    }

    /** Number of maximal straight runs of at least {@code min} squares. */
    private static int runs(GeneratedMap map, int min) {
        int count = 0;
        for (int[] d : new int[][] {{1, 0}, {0, 1}}) {
            for (int y = 0; y < map.getHeight(); y++) {
                for (int x = 0; x < map.getWidth(); x++) {
                    if (free(map, x, y) && !free(map, x - d[0], y - d[1])) {
                        int len = 0;
                        while (free(map, x + len * d[0], y + len * d[1])) {
                            len++;
                        }
                        count += len >= min ? 1 : 0;
                    }
                }
            }
        }
        return count;
    }

    private static boolean free(GeneratedMap map, int x, int y) {
        return x >= 0 && y >= 0 && x < map.getWidth() && y < map.getHeight() && !map.isWall(x, y);
    }

    private static int freeNeighbours(GeneratedMap map, int x, int y) {
        int n = 0;
        for (int[] d : DIRS) {
            n += free(map, x + d[0], y + d[1]) ? 1 : 0;
        }
        return n;
    }

    /** Squares with at most 2 free neighbours walked from a dead end (capped at 10). */
    private static int deadEndLength(GeneratedMap map, int x, int y) {
        Set<Point> seen = new HashSet<>();
        Point cur = Point.of(x, y);
        while (seen.size() < 10 && freeNeighbours(map, cur.getX(), cur.getY()) <= 2 && seen.add(cur)) {
            Point next = null;
            for (int[] d : DIRS) {
                Point n = Point.of(cur.getX() + d[0], cur.getY() + d[1]);
                if (free(map, n.getX(), n.getY()) && !seen.contains(n)) {
                    next = n;
                }
            }
            if (next == null) {
                break;
            }
            cur = next;
        }
        return seen.size();
    }

    private static double density(GeneratedMap map) {
        int walls = 0;
        for (int y = 0; y < map.getHeight(); y++) {
            for (int x = 0; x < map.getWidth(); x++) {
                walls += map.isWall(x, y) ? 1 : 0;
            }
        }
        return walls / (double) (map.getWidth() * map.getHeight());
    }

    static String ascii(GeneratedMap map) {
        return MapPreview.ascii(map);
    }
}
