package com.codingame.game.map.style;

import com.codingame.game.map.MapGrid;
import java.util.Random;
import java.util.function.IntPredicate;

/**
 * Rooms linked by doors. The left half of the board (center column included) is cut by a binary
 * space partition: each cut is a 1-square wall with one or two doors. The right half is the
 * mirror image, so the rooms touching the center column are shared by both sides. Large rooms may
 * get a pillar.
 *
 * <p>Parameters: smallest and largest room size, door width, chance of a second door, whether the
 * center column is a wall with doors (a front line) or open.
 */
final class RoomsStyle implements StyleBuilder {

    private int minRoom;
    private int maxRoom;
    private double wideDoor;
    private double secondDoor;
    private int center;

    @Override
    public void build(MapGrid grid, Random random) {
        minRoom = 2 + random.nextInt(2);
        maxRoom = minRoom + 2 + random.nextInt(2);
        wideDoor = 0.2 + 0.4 * random.nextDouble();
        secondDoor = 0.25 + 0.4 * random.nextDouble();
        int c = grid.getWidth() / 2;
        center = c;
        boolean centerWall = random.nextDouble() < 0.35;
        int right = centerWall ? c - 1 : c;
        if (centerWall) {
            wallWithDoors(grid, random, c, 0, c, grid.getHeight() - 1);
        }
        split(grid, random, 0, 0, right, grid.getHeight() - 1);
    }

    /** Recursively cuts the free rectangle [x0, x1] x [y0, y1]. */
    private void split(MapGrid grid, Random random, int x0, int y0, int x1, int y1) {
        int w = x1 - x0 + 1;
        int h = y1 - y0 + 1;
        boolean canV = w >= 2 * minRoom + 1;
        boolean canH = h >= 2 * minRoom + 1;
        boolean small = w <= maxRoom && h <= maxRoom;
        if ((!canV && !canH) || (small && random.nextDouble() < 0.3)) {
            decorate(grid, random, x0, y0, x1, y1);
            return;
        }
        boolean vertical;
        if (canV && canH) {
            vertical = random.nextDouble() < w / (double) (w + h);
        } else {
            vertical = canV;
        }
        if (vertical) {
            int s = pickCut(random, x0, w, k -> grid.isWall(k, y0 - 1) && grid.isWall(k, y1 + 1));
            if (s < 0) {
                decorate(grid, random, x0, y0, x1, y1);
                return;
            }
            wallWithDoors(grid, random, s, y0, s, y1);
            split(grid, random, x0, y0, s - 1, y1);
            split(grid, random, s + 1, y0, x1, y1);
        } else {
            int s = pickCut(random, y0, h, k -> grid.isWall(x0 - 1, k) && (x1 >= center || grid.isWall(x1 + 1, k)));
            if (s < 0) {
                decorate(grid, random, x0, y0, x1, y1);
                return;
            }
            wallWithDoors(grid, random, x0, s, x1, s);
            split(grid, random, x0, y0, x1, s - 1);
            split(grid, random, x0, s + 1, x1, y1);
        }
    }

    /**
     * Position of a cut in [start + minRoom, start + len - minRoom - 1] whose both ends lean on a wall
     * (never on a door of the enclosing walls), or -1.
     */
    private int pickCut(Random random, int start, int len, IntPredicate endsOnWalls) {
        int range = len - 2 * minRoom;
        int offset = random.nextInt(range);
        for (int i = 0; i < range; i++) {
            int s = start + minRoom + (offset + i) % range;
            if (endsOnWalls.test(s)) {
                return s;
            }
        }
        return -1;
    }

    /** Draws a straight wall from (x0, y0) to (x1, y1) and opens one or two doors in it. */
    private void wallWithDoors(MapGrid grid, Random random, int x0, int y0, int x1, int y1) {
        grid.fill(x0, y0, x1, y1, true);
        int len = Math.max(x1 - x0, y1 - y0) + 1;
        int doors = len >= 6 && random.nextDouble() < secondDoor ? 2 : 1;
        for (int d = 0; d < doors; d++) {
            int width = len >= 4 && random.nextDouble() < wideDoor ? 2 : 1;
            // spread the doors: door d lives in the d-th part of the wall
            int partStart = d * len / doors;
            int partLen = (d + 1) * len / doors - partStart;
            int pos = partStart + random.nextInt(Math.max(1, partLen - width + 1));
            for (int k = 0; k < width; k++) {
                int p = Math.min(len - 1, pos + k);
                if (x0 == x1) {
                    grid.set(x0, y0 + p, false);
                } else {
                    grid.set(x0 + p, y0, false);
                }
            }
        }
    }

    /** Big rooms sometimes get a pillar in the middle. */
    private void decorate(MapGrid grid, Random random, int x0, int y0, int x1, int y1) {
        int w = x1 - x0 + 1;
        int h = y1 - y0 + 1;
        if (w >= 5 && h >= 5 && random.nextDouble() < 0.5) {
            int cx = x0 + 2 + random.nextInt(w - 4);
            int cy = y0 + 2 + random.nextInt(h - 4);
            grid.set(cx, cy, true);
            if (w >= 6 && h >= 6 && random.nextBoolean()) {
                grid.fill(cx, cy, Math.min(cx + 1, x1 - 2), Math.min(cy + 1, y1 - 2), true);
            }
        }
    }
}
