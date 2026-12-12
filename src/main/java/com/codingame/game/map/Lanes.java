package com.codingame.game.map;

import java.util.Random;

/**
 * Straight corridors for rolling bombs (docs/DESIGN.md section 6): a bomb rolls straight until it
 * meets a wall or a robot, so long straight runs of free squares are where bombs matter.
 *
 * <p>The generator carves one very long lane on some maps ({@link #carve}) and rejects maps whose
 * longest straight run is too short ({@link #requiredRun}).
 */
public final class Lanes {

    /** Share of the maps that get a very long lane carved on purpose. */
    public static final double LONG_LANE_CHANCE = 0.4;
    /** A run at least this long counts as a lane. */
    public static final int MIN_LANE = 5;

    private Lanes() {
    }

    /** Longest straight run of free squares every map must contain. */
    public static int requiredRun(int width, int height) {
        return Math.max(MIN_LANE + 1, (width + 1) / 2);
    }

    /**
     * Carves one lane across most of the board: a free row or column that stops on a wall (or the
     * board edge). The grid writes the symmetric lane too.
     */
    public static void carve(MapGrid grid, Random random) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        if (random.nextDouble() < 0.6) {
            int margin = random.nextInt(2);
            int y = 1 + random.nextInt(h - 2);
            grid.fill(margin, y, w - 1 - margin, y, false);
        } else {
            int margin = random.nextInt(2);
            int x = 1 + random.nextInt(w - 2);
            grid.fill(x, margin, x, h - 1 - margin, false);
        }
    }

    /** Length of the longest straight run of free squares, horizontal or vertical. */
    public static int longestRun(boolean[][] walls) {
        return Math.max(longestRun(walls, true), longestRun(walls, false));
    }

    /** Number of maximal straight runs of at least {@code minLength} free squares. */
    public static int countRuns(boolean[][] walls, int minLength) {
        return countRuns(walls, true, minLength) + countRuns(walls, false, minLength);
    }

    private static int longestRun(boolean[][] walls, boolean horizontal) {
        int best = 0;
        int outer = horizontal ? walls.length : walls[0].length;
        int inner = horizontal ? walls[0].length : walls.length;
        for (int a = 0; a < outer; a++) {
            int run = 0;
            for (int b = 0; b < inner; b++) {
                boolean wall = horizontal ? walls[a][b] : walls[b][a];
                run = wall ? 0 : run + 1;
                best = Math.max(best, run);
            }
        }
        return best;
    }

    private static int countRuns(boolean[][] walls, boolean horizontal, int minLength) {
        int count = 0;
        int outer = horizontal ? walls.length : walls[0].length;
        int inner = horizontal ? walls[0].length : walls.length;
        for (int a = 0; a < outer; a++) {
            int run = 0;
            for (int b = 0; b <= inner; b++) {
                boolean wall = b == inner || (horizontal ? walls[a][b] : walls[b][a]);
                if (wall) {
                    count += run >= minLength ? 1 : 0;
                    run = 0;
                } else {
                    run++;
                }
            }
        }
        return count;
    }
}
