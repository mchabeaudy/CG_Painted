package com.codingame.game;

import com.codingame.game.map.MapSpec;
import com.codingame.game.map.MapStyle;
import java.util.Arrays;
import java.util.List;

/**
 * Everything that differs from one league to another (docs/DESIGN.md section 2). Every league is
 * a 2 vs 2 between 4 players.
 */
public final class League {

    /** First league with rolling bombs (BOMB command). */
    static final int BOMBS_LEAGUE = 2;
    public static final int LEAGUE_COUNT = 3;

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
                return new League(1, new MapSpec(11, 13, 7, 9, 1, false, List.of(MapStyle.ARENA)));
            case 2:
                return new League(2, new MapSpec(13, 17, 11, 12, 1, true, ALL_STYLES));
            case 3:
                return new League(3, new MapSpec(19, 23, 13, 15, 2, true, ALL_STYLES));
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
