package com.codingame.game.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.map.style.StyleBuilder;
import com.codingame.game.model.Point;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Unit tests of the generator building blocks. */
class MapToolsTest {

    private static MapGrid parse(Symmetry symmetry, String... rows) {
        MapGrid grid = new MapGrid(rows[0].length(), rows.length, symmetry);
        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) {
                if (rows[y].charAt(x) == '#') {
                    grid.set(x, y, true);
                }
            }
        }
        return grid;
    }

    private static boolean symmetric(MapGrid grid) {
        for (int y = 0; y < grid.getHeight(); y++) {
            for (int x = 0; x < grid.getWidth(); x++) {
                Point m = grid.mirror(Point.of(x, y));
                if (grid.isWall(x, y) != grid.isWall(m.getX(), m.getY())) {
                    return false;
                }
            }
        }
        return true;
    }

    @Test
    void gridWritesAreSymmetric() {
        MapGrid mirror = new MapGrid(7, 5, Symmetry.MIRROR_X);
        mirror.set(1, 0, true);
        assertTrue(mirror.isWall(5, 0));
        MapGrid rotate = new MapGrid(7, 5, Symmetry.ROTATE_180);
        rotate.set(1, 0, true);
        assertTrue(rotate.isWall(5, 4));
        assertFalse(rotate.isWall(5, 0));
        assertTrue(rotate.isWall(-1, 2), "outside is wall");
        assertFalse(rotate.isFree(7, 0));
    }

    @Test
    void connectLinksAreasWithTunnels() {
        MapGrid grid = parse(Symmetry.MIRROR_X,
                ".....#.....",
                ".....#.....",
                "#####.#####",
                ".....#.....",
                ".....#.....");
        assertTrue(Connectivity.componentCount(grid) > 1);
        Connectivity.connect(grid);
        assertEquals(1, Connectivity.componentCount(grid));
        assertTrue(symmetric(grid));
        assertTrue(grid.wallCount() >= 10, "big areas are linked, not walled up");
    }

    @Test
    void connectFillsTinyPockets() {
        MapGrid grid = parse(Symmetry.MIRROR_X,
                ".........",
                ".###.###.",
                ".#.#.#.#.",
                ".###.###.",
                ".........");
        Connectivity.connect(grid);
        assertEquals(1, Connectivity.componentCount(grid));
        assertTrue(grid.isWall(2, 2) && grid.isWall(6, 2));
    }

    @Test
    void longDeadEndsAreRemoved() {
        MapGrid grid = parse(Symmetry.MIRROR_X,
                ".............",
                ".............",
                "##.#######.##",
                "##.#######.##",
                "##.#######.##",
                "##.#######.##",
                "#############");
        assertEquals(4, DeadEnds.longest(grid, 10));
        DeadEnds.fix(grid, 3, new Random(1));
        assertTrue(DeadEnds.longest(grid, 10) <= 3, grid.toString());
        assertTrue(symmetric(grid));
        assertEquals(1, Connectivity.componentCount(grid));
    }

    @Test
    void spawnsAreFarFromTheEnemy() {
        MapGrid grid = new MapGrid(17, 11, Symmetry.ROTATE_180);
        for (int seed = 0; seed < 50; seed++) {
            var spawns = SpawnPlacer.spawns(grid, 4, new Random(seed));
            assertEquals(4, spawns.size());
            int[][] dist = Connectivity.distances(grid, spawns.get(0).getY() * 17 + spawns.get(0).getX());
            Point enemy = grid.mirror(spawns.get(0));
            assertTrue(dist[enemy.getY()][enemy.getX()] >= 8);
        }
    }

    @Test
    void everyStyleDrawsSymmetricWalls() {
        for (MapStyle style : MapStyle.values()) {
            for (Symmetry symmetry : Symmetry.values()) {
                for (int seed = 0; seed < 200; seed++) {
                    Random random = new Random(seed);
                    MapGrid grid = new MapGrid(13 + 2 * random.nextInt(8), 9 + random.nextInt(9), symmetry);
                    StyleBuilder.of(style).build(grid, random);
                    assertTrue(symmetric(grid), style + " " + symmetry + "\n" + grid);
                    assertTrue(grid.wallCount() > 0, style + " draws walls");
                }
            }
        }
    }
}
