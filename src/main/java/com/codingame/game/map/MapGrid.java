package com.codingame.game.map;

import com.codingame.game.model.Point;

/**
 * Mutable wall grid used while a map is being generated.
 *
 * <p>Every write goes through {@link #set(int, int, boolean)}, which also writes the symmetric
 * square: whatever sequence of writes a style performs, the grid stays symmetric. Out of the board
 * squares behave like walls for {@link #isWall(int, int)} and are never free.
 */
public final class MapGrid {

    /** 4-neighbourhood offsets (x, y). */
    public static final int[][] DIRS = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    private final int width;
    private final int height;
    private final Symmetry symmetry;
    private final boolean[][] walls;

    public MapGrid(int width, int height, Symmetry symmetry) {
        this.width = width;
        this.height = height;
        this.symmetry = symmetry;
        this.walls = new boolean[height][width];
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public Symmetry getSymmetry() {
        return symmetry;
    }

    public boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    /** True for walls and for squares outside the board. */
    public boolean isWall(int x, int y) {
        return !inside(x, y) || walls[y][x];
    }

    /** True for non-wall squares inside the board. */
    public boolean isFree(int x, int y) {
        return inside(x, y) && !walls[y][x];
    }

    /** Sets (x, y) and its symmetric image. Out of the board coordinates are ignored. */
    public void set(int x, int y, boolean wall) {
        if (!inside(x, y)) {
            return;
        }
        walls[y][x] = wall;
        walls[mirrorY(x, y)][mirrorX(x)] = wall;
    }

    /** Fills the rectangle [x0, x1] x [y0, y1] (inclusive, clipped), symmetric squares included. */
    public void fill(int x0, int y0, int x1, int y1, boolean wall) {
        for (int y = Math.max(0, y0); y <= Math.min(height - 1, y1); y++) {
            for (int x = Math.max(0, x0); x <= Math.min(width - 1, x1); x++) {
                set(x, y, wall);
            }
        }
    }

    public void fillAll(boolean wall) {
        fill(0, 0, width - 1, height - 1, wall);
    }

    public int mirrorX(int x) {
        return width - 1 - x;
    }

    public int mirrorY(int x, int y) {
        return symmetry == Symmetry.MIRROR_X ? y : height - 1 - y;
    }

    public Point mirror(Point p) {
        return symmetry.apply(p, width, height);
    }

    /** Number of free squares among the 4 neighbours. */
    public int freeNeighbours(int x, int y) {
        int n = 0;
        for (int[] d : DIRS) {
            if (isFree(x + d[0], y + d[1])) {
                n++;
            }
        }
        return n;
    }

    /** Number of walls (out of the board counts as wall) among the 8 surrounding squares. */
    public int wallsAround(int x, int y) {
        int n = 0;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if ((dx != 0 || dy != 0) && isWall(x + dx, y + dy)) {
                    n++;
                }
            }
        }
        return n;
    }

    /** Number of walls among the 4 neighbours, squares outside the board not counted. */
    public int boardWallNeighbours(int x, int y) {
        int n = 0;
        for (int[] d : DIRS) {
            if (inside(x + d[0], y + d[1]) && isWall(x + d[0], y + d[1])) {
                n++;
            }
        }
        return n;
    }

    /** Number of walls among the 8 surrounding squares, squares outside the board not counted. */
    public int boardWallsAround(int x, int y) {
        int n = 0;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if ((dx != 0 || dy != 0) && inside(x + dx, y + dy) && isWall(x + dx, y + dy)) {
                    n++;
                }
            }
        }
        return n;
    }

    public int wallCount() {
        int n = 0;
        for (boolean[] row : walls) {
            for (boolean w : row) {
                if (w) {
                    n++;
                }
            }
        }
        return n;
    }

    public double wallDensity() {
        return wallCount() / (double) (width * height);
    }

    /** Copy of the wall array, indexed [y][x]. */
    public boolean[][] toArray() {
        boolean[][] copy = new boolean[height][];
        for (int y = 0; y < height; y++) {
            copy[y] = walls[y].clone();
        }
        return copy;
    }

    /** ASCII rendering, '#' for walls, '.' otherwise. */
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        for (boolean[] row : walls) {
            for (boolean w : row) {
                sb.append(w ? '#' : '.');
            }
            sb.append('\n');
        }
        return sb.toString();
    }
}
