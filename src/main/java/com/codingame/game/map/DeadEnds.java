package com.codingame.game.map;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Removes long dead-end corridors: a robot walking into one can be sealed in for free, and they
 * make poor territory. A dead end is a free square with a single free neighbour; its corridor is
 * the chain of squares with at most two free neighbours that starts there.
 */
public final class DeadEnds {

    private DeadEnds() {
    }

    /** Length of the dead-end corridor starting at the tip (x, y), capped at {@code cap + 1}. */
    public static int corridorLength(MapGrid grid, int x, int y, int cap) {
        return corridor(grid, x, y, cap).size();
    }

    /** Squares (flat indexes) of the corridor starting at the dead-end tip (x, y). */
    private static List<Integer> corridor(MapGrid grid, int x, int y, int cap) {
        int w = grid.getWidth();
        List<Integer> path = new ArrayList<>();
        int px = -1;
        int py = -1;
        int cx = x;
        int cy = y;
        while (path.size() <= cap && grid.freeNeighbours(cx, cy) <= 2) {
            path.add(cy * w + cx);
            int nx = -1;
            int ny = -1;
            for (int[] d : MapGrid.DIRS) {
                int ax = cx + d[0];
                int ay = cy + d[1];
                if (grid.isFree(ax, ay) && (ax != px || ay != py)) {
                    nx = ax;
                    ny = ay;
                    break;
                }
            }
            if (nx < 0 || path.contains(ny * w + nx)) {
                break;
            }
            px = cx;
            py = cy;
            cx = nx;
            cy = ny;
        }
        return path;
    }

    /**
     * Opens or fills every dead-end corridor longer than {@code maxLength}. The tip is first linked
     * to another free area by removing one wall (this creates a loop); when that is impossible the
     * corridor is walled up. Changes are symmetric.
     */
    public static void fix(MapGrid grid, int maxLength, Random random) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        for (int pass = 0; pass < 20; pass++) {
            boolean changed = false;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (!grid.isFree(x, y) || grid.freeNeighbours(x, y) != 1) {
                        continue;
                    }
                    List<Integer> path = corridor(grid, x, y, maxLength);
                    if (path.size() <= maxLength) {
                        continue;
                    }
                    if (!braid(grid, x, y, path, random)) {
                        for (int cell : path) {
                            grid.set(cell % w, cell / w, true);
                        }
                    }
                    changed = true;
                }
            }
            if (!changed) {
                return;
            }
        }
    }

    /**
     * Removes a wall next to the tip (x, y) that touches a free square outside the corridor.
     *
     * @return false when no such wall exists
     */
    public static boolean braid(MapGrid grid, int x, int y, List<Integer> path, Random random) {
        int w = grid.getWidth();
        List<int[]> options = new ArrayList<>();
        for (int[] d : MapGrid.DIRS) {
            int wx = x + d[0];
            int wy = y + d[1];
            if (!grid.inside(wx, wy) || !grid.isWall(wx, wy)) {
                continue;
            }
            for (int[] e : MapGrid.DIRS) {
                int fx = wx + e[0];
                int fy = wy + e[1];
                if (grid.isFree(fx, fy) && !path.contains(fy * w + fx)) {
                    options.add(new int[] {wx, wy});
                    break;
                }
            }
        }
        if (options.isEmpty()) {
            return false;
        }
        int[] chosen = options.get(random.nextInt(options.size()));
        grid.set(chosen[0], chosen[1], false);
        return true;
    }

    /** Longest dead-end corridor of the grid (0 when there is none). */
    public static int longest(MapGrid grid, int cap) {
        int best = 0;
        for (int y = 0; y < grid.getHeight(); y++) {
            for (int x = 0; x < grid.getWidth(); x++) {
                if (grid.isFree(x, y) && grid.freeNeighbours(x, y) == 1) {
                    best = Math.max(best, corridorLength(grid, x, y, cap));
                }
            }
        }
        return best;
    }
}
