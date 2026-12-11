package com.codingame.game;

import com.codingame.game.map.MapSpec;
import com.codingame.game.map.MapStyle;
import java.util.Arrays;
import java.util.List;

/**
 * Everything that differs from one league to another (docs/DESIGN.md section 2). Every league is
 * a 1 vs 1.
 */
public final class League {

    /** First league with paint bombs. */
    static final int BOMBS_LEAGUE = 3;

    private static final List<MapStyle> ALL_STYLES = Arrays.asList(MapStyle.values());

    private final int level;
    private final MapSpec mapSpec;

    private League(int level, MapSpec mapSpec) {
        this.level = level;
        this.mapSpec = mapSpec;
    }

    public static League of(int level) {
        switch (level) {
            case 1:
                return new League(1, new MapSpec(13, 17, 9, 11, 1, false, List.of(MapStyle.ARENA)));
            case 2:
            case 3:
                return new League(level, new MapSpec(17, 23, 11, 15, 2, true, ALL_STYLES));
            case 4:
                return new League(4, new MapSpec(21, 27, 13, 17, 3, true, ALL_STYLES));
            default:
                throw new IllegalArgumentException("League " + level + " has not been implemented");
        }
    }

    public int getLevel() {
        return level;
    }

    /** What the map generator is asked for. */
    public MapSpec getMapSpec() {
        return mapSpec;
    }

    public int getRobotsPerPlayer() {
        return mapSpec.robotsPerPlayer;
    }

    public boolean hasPortals() {
        return mapSpec.portals;
    }

    public boolean hasBombs() {
        return level >= BOMBS_LEAGUE;
    }
}
