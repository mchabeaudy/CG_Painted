package com.codingame.game.map;

import com.codingame.game.model.Point;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Chooses the starting squares of team 0 (team 1 gets the symmetric images) and the portal
 * pairs. Works on a connected grid.
 */
public final class SpawnPlacer {

    /** Shortest run (entry or exit) a portal needs for bombs to be rolled through it. */
    static final int MIN_RUN = 3;

    /** Number of best-scored squares among which a portal is drawn. */
    private static final int TOP = 4;

    /** Two portals (and a portal and the other's exit) are at least this far apart (Manhattan). */
    private static final int MIN_PORTAL_GAP = 4;

    private SpawnPlacer() {
    }

    /** Smallest walking distance between a robot and the closest enemy robot. */
    public static int minEnemyDistance(int width) {
        return width / 2;
    }

    /**
     * Spawns of team 0: {@code count} free squares with at least 2 free neighbours (3 when
     * possible) in the left third of the board, one per horizontal band (top to bottom), at least
     * {@link #minEnemyDistance(int)} steps away from every enemy spawn.
     *
     * @return the spawns, or null when the grid has no valid placement
     */
    public static List<Point> spawns(MapGrid grid, int count, Random random) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        int maxX = Math.max(1, w / 3);
        List<Point> spawns = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int y0;
            int y1;
            if (count == 1) {
                y0 = h / 4;
                y1 = h - 1 - h / 4;
            } else {
                y0 = i * h / count;
                y1 = (i + 1) * h / count - 1;
            }
            // prefer the middle of the band so that robots are well spread
            int margin = count == 1 ? 0 : (y1 - y0 + 2) / 3;
            Point p = pick(grid, spawns, 0, maxX - 1, y0 + margin, y1 - margin, random);
            if (p == null) {
                p = pick(grid, spawns, 0, maxX - 1, y0, y1, random);
            }
            if (p == null) {
                p = pick(grid, spawns, 0, maxX - 1, 0, h - 1, random);
            }
            if (p == null) {
                return null;
            }
            spawns.add(p);
        }
        // robots must be spread vertically (the fallback of the loop above may have crowded them)
        int minY = spawns.stream().mapToInt(Point::getY).min().orElse(0);
        int maxY = spawns.stream().mapToInt(Point::getY).max().orElse(0);
        if (count > 1 && maxY - minY < h / 3) {
            return null;
        }
        return spawns;
    }

    private static Point pick(MapGrid grid, List<Point> placed, int x0, int x1, int y0, int y1, Random random) {
        int w = grid.getWidth();
        int minEnemy = minEnemyDistance(w);
        List<Point> good = new ArrayList<>();
        List<Point> ok = new ArrayList<>();
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                int free = grid.freeNeighbours(x, y);
                if (!grid.isFree(x, y) || free < 2) {
                    continue;
                }
                Point p = Point.of(x, y);
                int[][] dist = Connectivity.distances(grid, y * w + x);
                boolean valid = true;
                List<Point> enemies = new ArrayList<>();
                enemies.add(grid.mirror(p));
                for (Point q : placed) {
                    enemies.add(grid.mirror(q));
                    if (dist[q.getY()][q.getX()] < 3) {
                        valid = false;
                    }
                }
                for (Point e : enemies) {
                    int d = dist[e.getY()][e.getX()];
                    if (d < minEnemy) {
                        valid = false;
                    }
                }
                if (valid) {
                    (free >= 3 ? good : ok).add(p);
                }
            }
        }
        List<Point> from = good.isEmpty() ? ok : good;
        return from.isEmpty() ? null : from.get(random.nextInt(from.size()));
    }

    /** Free squares in a row from (x, y) (excluded) along (dx, dy), at most {@code cap}. */
    static int run(MapGrid grid, int x, int y, int dx, int dy, int cap) {
        int n = 0;
        while (n < cap && grid.isFree(x + (n + 1) * dx, y + (n + 1) * dy)) {
            n++;
        }
        return n;
    }

    /**
     * Interest of a portal square for rolling bombs, or -1 when no entry direction works. A bomb
     * rolled in direction d enters p (needs a free run of at least {@link #MIN_RUN} behind p) and
     * leaves at the mirror square m still moving along d (needs a free run ahead of m, the better
     * when it ends near the middle of the board). Corridor squares and central squares score more.
     */
    static double portalScore(MapGrid grid, Point p) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        Point m = grid.mirror(p);
        double best = -1;
        for (int[] d : MapGrid.DIRS) {
            int entry = run(grid, p.getX(), p.getY(), -d[0], -d[1], 6);
            int exit = run(grid, m.getX(), m.getY(), d[0], d[1], 6);
            if (entry < MIN_RUN || exit < MIN_RUN) {
                continue;
            }
            int ex = m.getX() + exit * d[0];
            int ey = m.getY() + exit * d[1];
            double toCentre = Math.abs(m.getX() - w / 2.0) + Math.abs(m.getY() - h / 2.0)
                    - Math.abs(ex - w / 2.0) - Math.abs(ey - h / 2.0);
            best = Math.max(best, entry + exit + (toCentre > 0 ? 2 : 0));
        }
        if (best < 0) {
            return -1;
        }
        int x = p.getX();
        int y = p.getY();
        boolean corridor = grid.freeNeighbours(x, y) == 2
                && (grid.isFree(x - 1, y) == grid.isFree(x + 1, y) || grid.isFree(x, y - 1) == grid.isFree(x, y + 1));
        double centrality = 1 - (Math.abs(x - w / 2.0) / (w / 2.0) + Math.abs(y - (h - 1) / 2.0) / (h / 2.0)) / 2;
        return best + (corridor ? 3 : 0) + 16 * centrality;
    }

    /**
     * Portal pairs: each links a square p of the left part to its symmetric image. Portals are far
     * from every spawn, not next to each other, away from the outer ring, and only placed where
     * walking from p to its image is long (so the shortcut matters). Squares are scored by
     * {@link #portalScore}; one of the best {@value #TOP} is drawn. Without any scored square no
     * pair is placed (a portal that bombs cannot use is not worth it).
     */
    public static List<Point[]> portals(MapGrid grid, List<Point> spawns0, int pairs, Random random) {
        int w = grid.getWidth();
        List<Point> spawnsAll = new ArrayList<>(spawns0);
        spawns0.forEach(p -> spawnsAll.add(grid.mirror(p)));
        int[] sources = spawnsAll.stream().mapToInt(p -> p.getY() * w + p.getX()).toArray();
        int[][] fromSpawn = Connectivity.distances(grid, sources);

        List<Point[]> result = new ArrayList<>();
        List<Point> taken = new ArrayList<>();
        for (int k = 0; k < pairs; k++) {
            Map<Point, Double> scores = scoreCandidates(grid, fromSpawn, taken);
            if (scores.isEmpty()) {
                break;
            }
            List<Point> ranked = new ArrayList<>(scores.keySet());
            ranked.sort((a, b) -> Double.compare(scores.get(b), scores.get(a)));
            Point p = ranked.get(random.nextInt(Math.min(TOP, ranked.size())));
            Point m = grid.mirror(p);
            result.add(new Point[] {p, m});
            taken.add(p);
            taken.add(m);
        }
        return result;
    }

    /**
     * Score of every acceptable portal square of the left part: far from the spawns and from the
     * portals already {@code taken}, a long walk away from its mirror image, and usable by bombs.
     * The map keeps the insertion order, so ties are ranked the same way on every run.
     */
    private static Map<Point, Double> scoreCandidates(MapGrid grid, int[][] fromSpawn, List<Point> taken) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        int minSpawnDistance = Math.max(3, w / 5);
        Map<Point, Double> scores = new LinkedHashMap<>();
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x <= w / 2 - 2; x++) {
                if (!grid.isFree(x, y) || grid.freeNeighbours(x, y) < 2 || fromSpawn[y][x] < minSpawnDistance) {
                    continue;
                }
                Point p = Point.of(x, y);
                if (taken.stream().anyMatch(t -> t.manhattan(p) < MIN_PORTAL_GAP)) {
                    continue;
                }
                Point m = grid.mirror(p);
                int walk = Connectivity.distances(grid, y * w + x)[m.getY()][m.getX()];
                if (walk >= (w * 3) / 5) {
                    double score = portalScore(grid, p);
                    if (score >= 0) {
                        scores.put(p, score);
                    }
                }
            }
        }
        return scores;
    }
}
