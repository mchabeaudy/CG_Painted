package com.codingame.game.map.style;

import com.codingame.game.map.MapGrid;
import com.codingame.game.map.Symmetry;
import com.codingame.game.map.style.Partition.Segment;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Braided maze. The board is cut into a lattice of rooms-cells (1 or 2 squares wide, palindromic
 * so both symmetries keep the lattice) separated by 1-square walls. A randomized depth-first
 * search opens a spanning tree, then dead ends are braided (a wall is knocked down) and a few more
 * walls are opened at random, which gives many loops and chokepoints.
 *
 * <p>Parameters: share of 2-wide corridors, braid probability, extra openings, chance that a
 * passage between two 2-wide cells is only 1 square wide.
 */
final class MazeStyle implements StyleBuilder {

    @Override
    public double minDensity() {
        return 0.22;
    }

    @Override
    public double maxDensity() {
        return 0.35;
    }

    @Override
    public void build(MapGrid grid, Random random) {
        double wideBias = 0.3 + 0.4 * random.nextDouble();
        double braid = 0.3 + 0.4 * random.nextDouble();
        double extra = 0.02 + 0.06 * random.nextDouble();
        double narrowDoor = 0.15 + 0.35 * random.nextDouble();

        List<Segment> cols = Partition.corridors(Partition.palindrome(grid.getWidth(), random, 1, 2, wideBias));
        List<Segment> rows = Partition.corridors(Partition.palindrome(grid.getHeight(), random, 1, 2, wideBias));
        Lattice lattice = new Lattice(cols, rows);

        grid.fillAll(true);
        carveCells(grid, lattice);
        openSpanningTree(grid, lattice, random, narrowDoor);
        braidDeadEnds(grid, lattice, random, braid, extra, narrowDoor);
    }

    /** Lattice of cells: column and row segments, a cell being their cross product. */
    private record Lattice(List<Segment> cols, List<Segment> rows) {
        int columnCount() {
            return cols.size();
        }

        int rowCount() {
            return rows.size();
        }

        boolean contains(int i, int j) {
            return i >= 0 && j >= 0 && i < columnCount() && j < rowCount();
        }
    }

    private static void carveCells(MapGrid grid, Lattice lattice) {
        for (Segment c : lattice.cols()) {
            for (Segment r : lattice.rows()) {
                grid.fill(c.start, r.start, c.end(), r.end(), false);
            }
        }
    }

    /** Randomized depth-first search over the lattice, opening the passage to each new cell. */
    private static void openSpanningTree(MapGrid grid, Lattice lattice, Random random, double narrowDoor) {
        boolean[][] visited = new boolean[lattice.rowCount()][lattice.columnCount()];
        List<int[]> stack = new ArrayList<>();
        int si = random.nextInt(lattice.columnCount());
        int sj = random.nextInt(lattice.rowCount());
        markVisited(visited, grid, si, sj);
        stack.add(new int[] {si, sj});
        while (!stack.isEmpty()) {
            int[] cur = stack.get(stack.size() - 1);
            List<int[]> next = new ArrayList<>();
            for (int[] d : MapGrid.DIRS) {
                int ni = cur[0] + d[0];
                int nj = cur[1] + d[1];
                if (lattice.contains(ni, nj) && !visited[nj][ni]) {
                    next.add(new int[] {ni, nj});
                }
            }
            if (next.isEmpty()) {
                stack.remove(stack.size() - 1);
                continue;
            }
            int[] n = next.get(random.nextInt(next.size()));
            open(grid, lattice, cur[0], cur[1], n[0], n[1], random, narrowDoor);
            markVisited(visited, grid, n[0], n[1]);
            stack.add(n);
        }
    }

    /** Knocks down a wall of dead-end cells (probability {@code braid}) and of any cell ({@code extra}). */
    private static void braidDeadEnds(MapGrid grid, Lattice lattice, Random random, double braid, double extra,
            double narrowDoor) {
        for (int j = 0; j < lattice.rowCount(); j++) {
            for (int i = 0; i < lattice.columnCount(); i++) {
                List<int[]> closed = new ArrayList<>();
                int openCount = 0;
                for (int[] d : MapGrid.DIRS) {
                    int ni = i + d[0];
                    int nj = j + d[1];
                    if (!lattice.contains(ni, nj)) {
                        continue;
                    }
                    if (isOpen(grid, lattice, i, j, ni, nj)) {
                        openCount++;
                    } else {
                        closed.add(new int[] {ni, nj});
                    }
                }
                if (closed.isEmpty()) {
                    continue;
                }
                if ((openCount <= 1 && random.nextDouble() < braid) || random.nextDouble() < extra) {
                    int[] n = closed.get(random.nextInt(closed.size()));
                    open(grid, lattice, i, j, n[0], n[1], random, narrowDoor);
                }
            }
        }
    }

    /**
     * Marks a lattice cell and its symmetric image: every opening is mirrored anyway, so the search
     * builds a spanning tree of the cells up to symmetry instead of opening everything twice.
     */
    private static void markVisited(boolean[][] visited, MapGrid grid, int i, int j) {
        int nr = visited.length;
        int nc = visited[0].length;
        visited[j][i] = true;
        int mj = grid.getSymmetry() == Symmetry.MIRROR_X ? j : nr - 1 - j;
        visited[mj][nc - 1 - i] = true;
    }

    /** Wall squares between two adjacent lattice cells: {x0, y0, x1, y1}. */
    private static int[] passage(Lattice lattice, int i, int j, int ni, int nj) {
        if (ni != i) {
            Segment r = lattice.rows().get(j);
            int x = lattice.cols().get(Math.min(i, ni)).end() + 1;
            return new int[] {x, r.start, x, r.end()};
        }
        Segment c = lattice.cols().get(i);
        int y = lattice.rows().get(Math.min(j, nj)).end() + 1;
        return new int[] {c.start, y, c.end(), y};
    }

    private static boolean isOpen(MapGrid grid, Lattice lattice, int i, int j, int ni, int nj) {
        int[] p = passage(lattice, i, j, ni, nj);
        for (int y = p[1]; y <= p[3]; y++) {
            for (int x = p[0]; x <= p[2]; x++) {
                if (grid.isFree(x, y)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void open(MapGrid grid, Lattice lattice, int i, int j, int ni, int nj, Random random,
            double narrowDoor) {
        int[] p = passage(lattice, i, j, ni, nj);
        int len = Math.max(p[2] - p[0], p[3] - p[1]) + 1;
        if (len == 2 && random.nextDouble() < narrowDoor) {
            int k = random.nextInt(2);
            if (p[0] == p[2]) {
                grid.set(p[0], p[1] + k, false);
            } else {
                grid.set(p[0] + k, p[1], false);
            }
            return;
        }
        grid.fill(p[0], p[1], p[2], p[3], false);
    }
}
