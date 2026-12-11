package com.codingame.game.map.style;

import com.codingame.game.map.MapGrid;
import java.util.List;
import java.util.Random;

/**
 * Wall islands of random shapes and sizes (blobs, bars, L/T/plus glyphs, blocks) floating in open
 * water, always separated by a moat of free squares so that the channels between them become the
 * chokepoints.
 *
 * <p>Parameters: target wall density, island size range, blob straightness, moat width (1 or 2).
 */
final class IslandsStyle implements StyleBuilder {

    @Override
    public void build(MapGrid grid, Random random) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        double target = 0.17 + 0.11 * random.nextDouble();
        int minSize = 3 + random.nextInt(3);
        int maxSize = minSize + 4 + random.nextInt(8);
        double straightness = 0.2 + 0.6 * random.nextDouble();
        int moat = random.nextDouble() < 0.25 ? 2 : 1;
        int goal = (int) Math.round(target * w * h);
        for (int attempt = 0; attempt < 400 && grid.wallCount() < goal; attempt++) {
            List<int[]> shape;
            double kind = random.nextDouble();
            if (kind < 0.6) {
                shape = Shapes.blob(random, minSize + random.nextInt(maxSize - minSize + 1), straightness);
            } else if (kind < 0.85) {
                shape = Shapes.glyph(random, 1 + random.nextInt(3));
            } else {
                shape = Shapes.rectangle(2 + random.nextInt(2), 2 + random.nextInt(3));
            }
            int ox = random.nextInt(w);
            int oy = random.nextInt(h);
            Shapes.tryPlace(grid, shape, ox, oy, attempt < 300 ? moat : 1, 1);
        }
    }
}
