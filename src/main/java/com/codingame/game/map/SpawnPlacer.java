package com.codingame.game.map;

import com.codingame.game.model.Point;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Chooses the starting squares of team 0 (team 1 gets the symmetric images) and the portal
 * pairs. Works on a connected grid.
 */
public final class SpawnPlacer {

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

    /**
     * Portal pairs: each links a square p of the left part to its symmetric image. Portals are far
     * from every spawn, not next to each other, and only placed where walking from p to its image
     * is long (so the shortcut matters).
     */
    public static List<Point[]> portals(MapGrid grid, List<Point> spawns0, int pairs, Random random) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        List<Point> spawnsAll = new ArrayList<>(spawns0);
        spawns0.forEach(p -> spawnsAll.add(grid.mirror(p)));
        int[] sources = spawnsAll.stream().mapToInt(p -> p.getY() * w + p.getX()).toArray();
        int[][] fromSpawn = Connectivity.distances(grid, sources);
        int minSpawnDistance = Math.max(3, w / 5);

        List<Point[]> result = new ArrayList<>();
        List<Point> taken = new ArrayList<>();
        for (int k = 0; k < pairs; k++) {
            List<Point> candidates = new ArrayList<>();
            for (int y = 0; y < h; y++) {
                for (int x = 1; x <= w / 2 - 2; x++) {
                    if (!grid.isFree(x, y) || grid.freeNeighbours(x, y) < 2
                            || fromSpawn[y][x] < minSpawnDistance) {
                        continue;
                    }
                    Point p = Point.of(x, y);
                    boolean farFromOthers = true;
                    for (Point t : taken) {
                        if (t.manhattan(p) < 4) {
                            farFromOthers = false;
                        }
                    }
                    if (!farFromOthers) {
                        continue;
                    }
                    Point m = grid.mirror(p);
                    int walk = Connectivity.distances(grid, y * w + x)[m.getY()][m.getX()];
                    if (walk >= (w * 3) / 5) {
                        candidates.add(p);
                    }
                }
            }
            if (candidates.isEmpty()) {
                break;
            }
            Point p = candidates.get(random.nextInt(candidates.size()));
            Point m = grid.mirror(p);
            result.add(new Point[] {p, m});
            taken.add(p);
            taken.add(m);
        }
        return result;
    }
}
