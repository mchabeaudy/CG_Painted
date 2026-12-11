package com.codingame.game.map;

import com.codingame.game.model.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Map generator entry point. PLACEHOLDER implementation (empty arena) until the real generator
 * with all the styles of docs/DESIGN.md lands.
 */
public final class MapGenerator {

    private MapGenerator() {
    }

    public static GeneratedMap generate(Random random, MapSpec spec) {
        int width = spec.minWidth + 2 * random.nextInt((spec.maxWidth - spec.minWidth) / 2 + 1);
        int height = spec.minHeight + random.nextInt(spec.maxHeight - spec.minHeight + 1);
        boolean[][] walls = new boolean[height][width];
        List<Point> left = new ArrayList<>();
        for (int i = 0; i < spec.robotsPerPlayer; i++) {
            left.add(Point.of(1, (i + 1) * height / (spec.robotsPerPlayer + 1)));
        }
        Symmetry symmetry = Symmetry.MIRROR_X;
        List<Point> right = new ArrayList<>();
        left.forEach(p -> right.add(symmetry.apply(p, width, height)));
        return new GeneratedMap(walls, Arrays.asList(left, right), new ArrayList<>(), symmetry, MapStyle.ARENA);
    }
}
