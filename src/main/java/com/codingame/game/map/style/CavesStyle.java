package com.codingame.game.map.style;

import com.codingame.game.map.MapGrid;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Organic caves. Rock seeds are spread evenly over the board (some on the edge), then every rock
 * mass grows one square per round, preferring squares that touch it on several sides, until the
 * target density is reached. Masses grow into each other, so the result is a network of rounded,
 * winding rock walls with uneven passages, without the big voids a pure cellular automaton gives
 * on small boards. A final pass removes isolated specks and fills one-square notches.
 *
 * <p>Parameters: target density (24-33%), seed spacing (feature size), share of seeds on the edge,
 * roundness of the growth.
 */
final class CavesStyle implements StyleBuilder {

    @Override
    public void build(MapGrid grid, Random random) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        double target = 0.24 + 0.09 * random.nextDouble();
        int spacing = 4 + random.nextInt(3);
        double edgeSeeds = 0.15 + 0.25 * random.nextDouble();
        double roundness = 1.2 + 1.3 * random.nextDouble();

        List<List<int[]>> masses = new ArrayList<>();
        List<int[]> seeds = new ArrayList<>();
        for (int attempt = 0; attempt < 300; attempt++) {
            int x;
            int y;
            if (random.nextDouble() < edgeSeeds) {
                // a seed on the board edge
                boolean vertical = random.nextBoolean();
                x = vertical ? (random.nextBoolean() ? 0 : w - 1) : random.nextInt(w);
                y = vertical ? random.nextInt(h) : (random.nextBoolean() ? 0 : h - 1);
            } else {
                x = 1 + random.nextInt(w - 2);
                y = 1 + random.nextInt(h - 2);
            }
            if (farFrom(grid, seeds, x, y, spacing)) {
                seeds.add(new int[] {x, y});
                seeds.add(new int[] {grid.mirrorX(x), grid.mirrorY(x, y)});
                List<int[]> mass = new ArrayList<>();
                mass.add(new int[] {x, y});
                masses.add(mass);
                grid.set(x, y, true);
            }
        }

        int goal = (int) Math.round(target * w * h);
        boolean grew = true;
        while (grid.wallCount() < goal && grew) {
            grew = false;
            for (List<int[]> mass : masses) {
                if (grid.wallCount() >= goal) {
                    break;
                }
                grew |= grow(grid, mass, random, roundness);
            }
        }
        polish(grid);
    }

    private static boolean farFrom(MapGrid grid, List<int[]> seeds, int x, int y, int spacing) {
        for (int[] s : seeds) {
            if (Math.abs(s[0] - x) < spacing && Math.abs(s[1] - y) < spacing) {
                return false;
            }
        }
        return true;
    }

    /** Adds one free square touching the mass, weighted by how many rock squares it touches. */
    private static boolean grow(MapGrid grid, List<int[]> mass, Random random, double roundness) {
        List<int[]> options = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        double total = 0;
        for (int[] c : mass) {
            for (int[] d : MapGrid.DIRS) {
                int x = c[0] + d[0];
                int y = c[1] + d[1];
                if (!grid.isFree(x, y)) {
                    continue;
                }
                int touching = 0;
                for (int[] e : MapGrid.DIRS) {
                    // squares of the board only: the edge must not attract the growth
                    if (grid.inside(x + e[0], y + e[1]) && grid.isWall(x + e[0], y + e[1])) {
                        touching++;
                    }
                }
                double weight = Math.pow(roundness, touching);
                options.add(new int[] {x, y});
                weights.add(weight);
                total += weight;
            }
        }
        if (options.isEmpty()) {
            return false;
        }
        double r = random.nextDouble() * total;
        int i = 0;
        while (i < options.size() - 1 && r >= weights.get(i)) {
            r -= weights.get(i);
            i++;
        }
        int[] chosen = options.get(i);
        grid.set(chosen[0], chosen[1], true);
        mass.add(chosen);
        return true;
    }

    /** Removes rock specks (at most one rock neighbour) and fills free notches (3 rock sides). */
    private static void polish(MapGrid grid) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        boolean[][] next = grid.toArray();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rock = rockAround(grid, x, y);
                if (grid.isWall(x, y) && rock <= 1) {
                    next[y][x] = false;
                } else if (grid.isFree(x, y) && grid.freeNeighbours(x, y) == 1 && rock >= 6) {
                    next[y][x] = true;
                }
            }
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                grid.set(x, y, next[y][x]);
            }
        }
    }

    /** Rock squares among the 8 neighbours inside the board. */
    private static int rockAround(MapGrid grid, int x, int y) {
        int around = 0;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if ((dx != 0 || dy != 0) && grid.inside(x + dx, y + dy) && grid.isWall(x + dx, y + dy)) {
                    around++;
                }
            }
        }
        return around;
    }
}
