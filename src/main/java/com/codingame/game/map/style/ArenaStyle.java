package com.codingame.game.map.style;

import com.codingame.game.map.MapGrid;
import java.util.List;
import java.util.Random;

/**
 * Open field with a few obstacles: either pillars and small blocks scattered at random, or a
 * jittered lattice of pillars. Every obstacle keeps a free moat around it, so there are no
 * corridors: the fight is about drawing big loops quickly.
 *
 * <p>Parameters: layout (scattered or lattice), target wall density (8-18%), obstacle sizes,
 * lattice spacing.
 */
final class ArenaStyle implements StyleBuilder {

    @Override
    public double minDensity() {
        return 0.08;
    }

    @Override
    public double maxDensity() {
        return 0.2;
    }

    @Override
    public void build(MapGrid grid, Random random) {
        double target = 0.09 + 0.08 * random.nextDouble();
        if (random.nextDouble() < 0.4) {
            lattice(grid, random);
        }
        scattered(grid, random, target);
    }

    /** Adds scattered obstacles until the wall density reaches {@code target}. */
    private static void scattered(MapGrid grid, Random random, double target) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        int goal = (int) Math.round(target * w * h);
        int maxSize = 1 + random.nextInt(4);
        for (int attempt = 0; attempt < 400 && grid.wallCount() < goal; attempt++) {
            List<int[]> shape;
            int size = 1 + random.nextInt(maxSize);
            if (size == 4 && random.nextBoolean()) {
                shape = Shapes.rectangle(2, 2);
            } else {
                shape = Shapes.blob(random, size, 0.7);
            }
            Shapes.tryPlace(grid, shape, random.nextInt(w), random.nextInt(h), 1, 1);
        }
    }

    private static void lattice(MapGrid grid, Random random) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        int step = 3 + random.nextInt(2);
        int ox = 1 + random.nextInt(step - 1);
        int oy = 1 + random.nextInt(step - 1);
        double keep = 0.65 + 0.3 * random.nextDouble();
        double bar = step == 4 ? 0.2 + 0.5 * random.nextDouble() : 0.15;
        boolean horizontalBars = random.nextBoolean();
        for (int y = oy; y < h - 1; y += step) {
            for (int x = ox; x < w - 1; x += step) {
                if (random.nextDouble() >= keep) {
                    continue;
                }
                List<int[]> shape = random.nextDouble() < bar
                        ? Shapes.rectangle(horizontalBars ? 2 : 1, horizontalBars ? 1 : 2)
                        : Shapes.rectangle(1, 1);
                Shapes.tryPlace(grid, shape, x, y, 1, 1);
            }
        }
    }
}
