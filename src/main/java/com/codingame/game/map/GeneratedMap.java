package com.codingame.game.map;

import com.codingame.game.model.Point;
import java.util.Collections;
import java.util.List;

/**
 * Output of the map generator. Guarantees (checked by tests):
 * <ul>
 * <li>walls[y][x] is symmetric by {@link #getSymmetry()}</li>
 * <li>every non-wall square is reachable from every other one on foot</li>
 * <li>4 spawn lists (one per player) of robotsPerPlayer squares, all distinct and non-wall;
 * players 0 and 2 (team 0) spawn on the left part, spawns.get(1).get(i) is the symmetric image
 * of spawns.get(0).get(i) and spawns.get(3).get(i) the image of spawns.get(2).get(i)</li>
 * <li>each portal pair links two non-wall squares that are symmetric images of each other, no
 * portal on a spawn</li>
 * </ul>
 */
public final class GeneratedMap {

    private final int width;
    private final int height;
    private final boolean[][] walls;
    private final List<List<Point>> spawns;
    private final List<Point[]> portalPairs;
    private final Symmetry symmetry;
    private final MapStyle style;

    public GeneratedMap(boolean[][] walls, List<List<Point>> spawns, List<Point[]> portalPairs,
            Symmetry symmetry, MapStyle style) {
        this.height = walls.length;
        this.width = walls[0].length;
        this.walls = walls;
        this.spawns = Collections.unmodifiableList(spawns);
        this.portalPairs = Collections.unmodifiableList(portalPairs);
        this.symmetry = symmetry;
        this.style = style;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public boolean isWall(int x, int y) {
        return walls[y][x];
    }

    public boolean[][] getWalls() {
        return walls;
    }

    /** spawns.get(playerIndex) = starting squares of that player's robots, in robot order. */
    public List<List<Point>> getSpawns() {
        return spawns;
    }

    public List<Point[]> getPortalPairs() {
        return portalPairs;
    }

    public Symmetry getSymmetry() {
        return symmetry;
    }

    public MapStyle getStyle() {
        return style;
    }

    public Point mirror(Point p) {
        return symmetry.apply(p, width, height);
    }
}
