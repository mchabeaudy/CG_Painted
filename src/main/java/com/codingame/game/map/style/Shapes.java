package com.codingame.game.map.style;

import com.codingame.game.map.MapGrid;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Small wall shapes (lists of {dx, dy} offsets) and their placement with a free moat. */
final class Shapes {

    private Shapes() {
    }

    static List<int[]> rectangle(int w, int h) {
        List<int[]> cells = new ArrayList<>();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                cells.add(new int[] {x, y});
            }
        }
        return cells;
    }

    /** Random connected blob of {@code size} squares grown from (0, 0). */
    static List<int[]> blob(Random random, int size, double straightness) {
        List<int[]> cells = new ArrayList<>();
        Set<Long> used = new HashSet<>();
        cells.add(new int[] {0, 0});
        used.add(key(0, 0));
        int[] last = {0, 0};
        int[] lastDir = MapGrid.DIRS[random.nextInt(4)];
        int guard = 0;
        while (cells.size() < size && guard++ < size * 30) {
            int[] from;
            int[] dir;
            if (random.nextDouble() < straightness) {
                from = last;
                dir = lastDir;
            } else {
                from = cells.get(random.nextInt(cells.size()));
                dir = MapGrid.DIRS[random.nextInt(4)];
            }
            int nx = from[0] + dir[0];
            int ny = from[1] + dir[1];
            if (used.add(key(nx, ny))) {
                last = new int[] {nx, ny};
                lastDir = dir;
                cells.add(last);
            }
        }
        return cells;
    }

    /** L, T, plus or bar shape with arms of the given length. */
    static List<int[]> glyph(Random random, int arm) {
        List<int[]> cells = new ArrayList<>();
        int kind = random.nextInt(4);
        cells.add(new int[] {0, 0});
        for (int i = 1; i <= arm; i++) {
            switch (kind) {
                case 0: // L
                    cells.add(new int[] {i, 0});
                    cells.add(new int[] {0, i});
                    break;
                case 1: // T
                    cells.add(new int[] {i, 0});
                    cells.add(new int[] {-i, 0});
                    cells.add(new int[] {0, i});
                    break;
                case 2: // plus
                    cells.add(new int[] {i, 0});
                    cells.add(new int[] {-i, 0});
                    cells.add(new int[] {0, i});
                    cells.add(new int[] {0, -i});
                    break;
                default: // bar
                    cells.add(new int[] {i, 0});
                    cells.add(new int[] {-i, 0});
                    break;
            }
        }
        return random.nextBoolean() ? cells : transpose(cells);
    }

    static List<int[]> transpose(List<int[]> cells) {
        List<int[]> out = new ArrayList<>();
        for (int[] c : cells) {
            out.add(new int[] {c[1], c[0]});
        }
        return out;
    }

    /**
     * Places the shape at (ox, oy) if the shape and its symmetric image keep a free moat of
     * {@code moat} squares (Chebyshev distance) to every existing wall and {@code margin} squares to
     * the board edges.
     *
     * @return true if placed
     */
    static boolean tryPlace(MapGrid grid, List<int[]> shape, int ox, int oy, int moat, int margin) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        Set<Long> target = new HashSet<>();
        for (int[] c : shape) {
            int x = ox + c[0];
            int y = oy + c[1];
            if (x < margin || y < margin || x >= w - margin || y >= h - margin) {
                return false;
            }
            target.add(key(x, y));
            target.add(key(grid.mirrorX(x), grid.mirrorY(x, y)));
        }
        for (long k : target) {
            int x = (int) (k >> 32);
            int y = (int) k;
            for (int dy = -moat; dy <= moat; dy++) {
                for (int dx = -moat; dx <= moat; dx++) {
                    int ax = x + dx;
                    int ay = y + dy;
                    if (grid.inside(ax, ay) && grid.isWall(ax, ay) && !target.contains(key(ax, ay))) {
                        return false;
                    }
                }
            }
        }
        for (int[] c : shape) {
            grid.set(ox + c[0], oy + c[1], true);
        }
        return true;
    }

    private static long key(int x, int y) {
        return ((long) x << 32) | (y & 0xffffffffL);
    }
}
