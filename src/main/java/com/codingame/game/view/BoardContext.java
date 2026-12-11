package com.codingame.game.view;

import com.codingame.gameengine.module.entities.Entity;
import com.codingame.gameengine.module.entities.GraphicEntityModule;
import com.codingame.gameengine.module.entities.Group;
import com.codingame.gameengine.module.toggle.ToggleModule;
import com.codingame.gameengine.module.tooltip.TooltipModule;

/**
 * What every element drawn on the board needs: the modules, the board group (placed at
 * ({@code originX}, {@code originY}) in the viewer) and its geometry.
 */
record BoardContext(GraphicEntityModule graphics, TooltipModule tooltips, ToggleModule toggles, Group group,
        int originX, int originY, Grid grid) {

    int tile() {
        return grid.tile();
    }

    /** Adds the entities to the board group. */
    void add(Entity<?>... entities) {
        group.add(entities);
    }

    /** Commits the current state of the entities at {@code time} (fraction of the frame). */
    void commit(double time, Entity<?>... entities) {
        graphics.commitEntityState(time, entities);
    }
}
