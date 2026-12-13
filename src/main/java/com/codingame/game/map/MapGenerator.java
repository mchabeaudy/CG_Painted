package com.codingame.game.map;

import com.codingame.game.map.style.StyleBuilder;
import com.codingame.game.model.Point;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Map generator entry point (docs/DESIGN.md §6).
 *
 * <p>Steps: pick size, style and symmetry; let the style draw walls on a {@link MapGrid} (which
 * keeps every write symmetric); repair the result (connect every area, open or fill long dead
 * ends); check the wall density; place the spawns and the portals. A draft that fails a check is
 * drawn again with the same {@link Random}, so the result only depends on the seed and the spec.
 */
public final class MapGenerator {

    /** Wall density bounds of every map (each style narrows them, see {@link StyleBuilder}). */
    public static final double MIN_DENSITY = 0.08;
    public static final double MAX_DENSITY = 0.35;
    /** Longest dead-end corridor allowed. */
    public static final int MAX_DEAD_END = 3;

    static final int MAX_ATTEMPTS = 200;
    private static final AtomicInteger FALLBACKS = new AtomicInteger();

    private MapGenerator() {
    }

    /** Number of times no draft was valid and the empty board was used (for tests and tools). */
    public static int fallbackCount() {
        return FALLBACKS.get();
    }

    /** Random size, style (among {@code spec.styles}) and symmetry. */
    public static GeneratedMap generate(Random random, MapSpec spec) {
        int width = spec.minWidth + 2 * random.nextInt((spec.maxWidth - spec.minWidth) / 2 + 1);
        int height = spec.minHeight + random.nextInt(spec.maxHeight - spec.minHeight + 1);
        MapStyle style = spec.styles.get(random.nextInt(spec.styles.size()));
        Symmetry symmetry = random.nextBoolean() ? Symmetry.MIRROR_X : Symmetry.ROTATE_180;
        return generate(random, spec, width, height, style, symmetry);
    }

    /**
     * Map of a given size, style and symmetry (for tests and tools). The width must be odd.
     */
    public static GeneratedMap generate(Random random, MapSpec spec, int width, int height, MapStyle style,
            Symmetry symmetry) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            MapGrid grid = new MapGrid(width, height, symmetry);
            StyleBuilder.of(style).build(grid, random);
            if (random.nextDouble() < Lanes.LONG_LANE_CHANCE) {
                Lanes.carve(grid, random);
            }
            GeneratedMap map = finish(grid, random, spec, style, true);
            if (map != null) {
                return map;
            }
        }
        FALLBACKS.incrementAndGet();
        MapGrid grid = new MapGrid(width, height, symmetry);
        GeneratedMap map = finish(grid, random, spec, MapStyle.ARENA, false);
        if (map == null) {
            throw new IllegalStateException("no valid map for " + width + "x" + height);
        }
        return map;
    }

    /**
     * Repairs and checks a draft; null if it must be drawn again.
     *
     * @param checkDensity false only for the last resort empty board
     */
    static GeneratedMap finish(MapGrid grid, Random random, MapSpec spec, MapStyle style, boolean checkDensity) {
        for (int pass = 0; pass < 4; pass++) {
            Connectivity.connect(grid);
            DeadEnds.fix(grid, MAX_DEAD_END, random);
            if (Connectivity.componentCount(grid) == 1 && DeadEnds.longest(grid, MAX_DEAD_END) <= MAX_DEAD_END) {
                break;
            }
        }
        if (Connectivity.componentCount(grid) != 1 || DeadEnds.longest(grid, MAX_DEAD_END) > MAX_DEAD_END) {
            return null;
        }
        if (checkDensity && Lanes.longestRun(grid.toArray()) < Lanes.requiredRun(grid.getWidth(), grid.getHeight())) {
            return null;
        }
        double density = grid.wallDensity();
        StyleBuilder builder = StyleBuilder.of(style);
        double min = Math.max(MIN_DENSITY, builder.minDensity());
        double max = Math.min(MAX_DENSITY, builder.maxDensity());
        if (checkDensity && (density < min || density > max)) {
            return null;
        }
        // team 0 (players 0 and 2) spawns on one side, team 1 gets the symmetric images
        List<Point> left = SpawnPlacer.spawns(grid, 2 * spec.robotsPerPlayer, random);
        if (left == null) {
            return null;
        }
        List<List<Point>> spawns = new ArrayList<>();
        for (int player = 0; player < 4; player++) {
            spawns.add(new ArrayList<>());
        }
        // the bands alternate between the two allies: player 0 gets the even ones, player 2 the odd ones
        for (int i = 0; i < left.size(); i++) {
            int player = i % 2 == 0 ? 0 : 2;
            spawns.get(player).add(left.get(i));
            spawns.get(player + 1).add(grid.mirror(left.get(i)));
        }
        List<Point[]> portals = Collections.emptyList();
        if (spec.portals && random.nextBoolean()) {
            portals = SpawnPlacer.portals(grid, left, 1 + random.nextInt(2), random);
        }
        List<List<Point>> frozen = new ArrayList<>();
        spawns.forEach(list -> frozen.add(Collections.unmodifiableList(list)));
        return new GeneratedMap(grid.toArray(), frozen, new ArrayList<>(portals), grid.getSymmetry(), style);
    }
}
