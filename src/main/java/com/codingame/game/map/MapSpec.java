package com.codingame.game.map;

import java.util.Collections;
import java.util.List;

/** What the referee asks the map generator for. Width bounds are odd numbers. */
public final class MapSpec {

    public final int minWidth;
    public final int maxWidth;
    public final int minHeight;
    public final int maxHeight;
    public final int robotsPerPlayer;
    public final boolean portals;
    public final List<MapStyle> styles;

    public MapSpec(int minWidth, int maxWidth, int minHeight, int maxHeight, int robotsPerPlayer,
            boolean portals, List<MapStyle> styles) {
        this.minWidth = minWidth;
        this.maxWidth = maxWidth;
        this.minHeight = minHeight;
        this.maxHeight = maxHeight;
        this.robotsPerPlayer = robotsPerPlayer;
        this.portals = portals;
        this.styles = Collections.unmodifiableList(styles);
    }
}
