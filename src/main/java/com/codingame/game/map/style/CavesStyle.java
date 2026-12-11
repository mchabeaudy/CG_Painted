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

    /** Seed placement attempts. */
    private static final int SEED_ATTEMPTS = 300;
    /** A free square with at most this many free neighbours and this many rock sides is a notch. */
    private static final int NOTCH_FREE_NEIGHBOURS = 1;
    private static final int NOTCH_MIN_ROCK_AROUND = 6;
    /** A rock square with at most this many rock neighbours is a speck. */
    private static final int SPECK_MAX_ROCK_AROUND = 1;

    @Override
    public void build(MapGrid grid, Random random) {
        double target = 0.24 + 0.09 * random.nextDouble();
        int spacing = 4 + random.nextInt(3);
        double edgeSeeds = 0.15 + 0.25 * random.nextDouble();
        double roundness = 1.2 + 1.3 * random.nextDouble();

        List<List<int[]>> masses = plantSeeds(grid, random, spacing, edgeSeeds);
        int goal = (int) Math.round(target * grid.getWidth() * grid.getHeight());
        growMasses(grid, masses, goal, roundness, random);
        polish(grid);
    }

    /** Plants one rock mass per accepted seed (and its mirror image) and returns the masses. */
    private static List<List<int[]>> plantSeeds(MapGrid grid, Random random, int spacing, double edgeSeeds) {
        List<List<int[]>> masses = new ArrayList<>();
        List<int[]> seeds = new ArrayList<>();
        for (int attempt = 0; attempt < SEED_ATTEMPTS; attempt++) {
            int[] seed = random.nextDouble() < edgeSeeds
                    ? randomEdgeSquare(grid, random)
                    : randomInnerSquare(grid, random);
            int x = seed[0];
            int y = seed[1];
            if (farFrom(seeds, x, y, spacing)) {
                seeds.add(new int[] {x, y});
                seeds.add(new int[] {grid.mirrorX(x), grid.mirrorY(x, y)});
                List<int[]> mass = new ArrayList<>();
                mass.add(new int[] {x, y});
                masses.add(mass);
                grid.set(x, y, true);
            }
        }
        return masses;
    }

    private static int[] randomEdgeSquare(MapGrid grid, Random random) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        boolean vertical = random.nextBoolean();
        int x = vertical ? (random.nextBoolean() ? 0 : w - 1) : random.nextInt(w);
        int y = vertical ? random.nextInt(h) : (random.nextBoolean() ? 0 : h - 1);
        return new int[] {x, y};
    }

    private static int[] randomInnerSquare(MapGrid grid, Random random) {
        int x = 1 + random.nextInt(grid.getWidth() - 2);
        int y = 1 + random.nextInt(grid.getHeight() - 2);
        return new int[] {x, y};
    }

    /** Round-robin growth of the masses until the wall goal is reached or nothing can grow. */
    private static void growMasses(MapGrid grid, List<List<int[]>> masses, int goal, double roundness,
            Random random) {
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
    }

    private static boolean farFrom(List<int[]> seeds, int x, int y, int spacing) {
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
                // squares of the board only: the edge must not attract the growth
                double weight = Math.pow(roundness, grid.boardWallNeighbours(x, y));
                options.add(new int[] {x, y});
                weights.add(weight);
                total += weight;
            }
        }
        if (options.isEmpty()) {
            return false;
        }
        int[] chosen = options.get(pickWeighted(weights, random.nextDouble() * total));
        grid.set(chosen[0], chosen[1], true);
        mass.add(chosen);
        return true;
    }

    /** Index at which the running sum of {@code weights} first exceeds {@code r} (last as fallback). */
    private static int pickWeighted(List<Double> weights, double r) {
        int i = 0;
        while (i < weights.size() - 1 && r >= weights.get(i)) {
            r -= weights.get(i);
            i++;
        }
        return i;
    }

    /** Removes rock specks (at most one rock neighbour) and fills free notches (3 rock sides). */
    private static void polish(MapGrid grid) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        boolean[][] next = grid.toArray();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rock = grid.boardWallsAround(x, y);
                if (grid.isWall(x, y) && rock <= SPECK_MAX_ROCK_AROUND) {
                    next[y][x] = false;
                } else if (grid.isFree(x, y) && grid.freeNeighbours(x, y) == NOTCH_FREE_NEIGHBOURS
                        && rock >= NOTCH_MIN_ROCK_AROUND) {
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
}
