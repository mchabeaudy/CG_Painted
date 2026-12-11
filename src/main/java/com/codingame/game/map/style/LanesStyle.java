package com.codingame.game.map.style;

import com.codingame.game.map.MapGrid;
import com.codingame.game.map.style.Partition.Segment;
import java.util.List;
import java.util.Random;

/**
 * Long parallel lanes, horizontal or vertical, separated by 1-square wall lines with a few gaps.
 * Lines are palindromic so both symmetries keep them straight; a line may stop short of the board
 * edge to open a side passage.
 *
 * <p>Parameters: orientation, lane width (2-3), number of gaps per line, gap width, open ends.
 */
final class LanesStyle implements StyleBuilder {

    @Override
    public void build(MapGrid grid, Random random) {
        // horizontal lanes run along the long side most of the time
        boolean horizontal = random.nextDouble() < 0.65;
        int across = horizontal ? grid.getHeight() : grid.getWidth();
        int along = horizontal ? grid.getWidth() : grid.getHeight();
        double wideBias = 0.1 + 0.3 * random.nextDouble();
        int minGaps = 1 + random.nextInt(2);
        double wideGap = 0.15 + 0.35 * random.nextDouble();
        double openEnd = 0.15 + 0.3 * random.nextDouble();

        List<Segment> segments = Partition.palindrome(across, random, 2, 3, wideBias);
        for (Segment s : segments) {
            if (s.corridor) {
                continue;
            }
            int line = s.start;
            int from = random.nextDouble() < openEnd ? 1 : 0;
            int to = along - 1 - (random.nextDouble() < openEnd ? 1 : 0);
            draw(grid, horizontal, line, from, to, true);
            int gaps = minGaps + (along >= 20 ? random.nextInt(2) : 0);
            for (int g = 0; g < gaps; g++) {
                // spread gaps: gap g lives in the g-th part of the line
                int partStart = g * along / gaps;
                int partLen = (g + 1) * along / gaps - partStart;
                int width = random.nextDouble() < wideGap ? 2 : 1;
                int pos = partStart + random.nextInt(Math.max(1, partLen - width + 1));
                draw(grid, horizontal, line, pos, pos + width - 1, false);
            }
        }
    }

    private static void draw(MapGrid grid, boolean horizontal, int line, int from, int to, boolean wall) {
        if (horizontal) {
            grid.fill(from, line, to, line, wall);
        } else {
            grid.fill(line, from, line, to, wall);
        }
    }
}
