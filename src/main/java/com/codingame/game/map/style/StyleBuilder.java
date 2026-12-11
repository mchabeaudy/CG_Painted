package com.codingame.game.map.style;

import com.codingame.game.map.MapGrid;
import com.codingame.game.map.MapStyle;
import java.util.Random;

/**
 * Draws the walls of one map style on an empty, symmetric {@link MapGrid}. Builders do not need
 * to care about connectivity, dead ends or spawns: the generator repairs and checks the result
 * afterwards. They must only use the given {@link Random}.
 */
public interface StyleBuilder {

    void build(MapGrid grid, Random random);

    /** Drafts with fewer walls (after repairs) are drawn again: they would not look like the style. */
    default double minDensity() {
        return 0.14;
    }

    /** Drafts with more walls (after repairs) are drawn again. */
    default double maxDensity() {
        return 0.35;
    }

    /** Builder of the given style. */
    static StyleBuilder of(MapStyle style) {
        switch (style) {
            case MAZE:
                return new MazeStyle();
            case CAVES:
                return new CavesStyle();
            case ROOMS:
                return new RoomsStyle();
            case LANES:
                return new LanesStyle();
            case ISLANDS:
                return new IslandsStyle();
            case ARENA:
            default:
                return new ArenaStyle();
        }
    }
}
