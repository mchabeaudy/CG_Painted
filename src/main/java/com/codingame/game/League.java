package com.codingame.game;

import com.codingame.game.action.ActionType;
import com.codingame.game.map.MapSpec;
import com.codingame.game.map.MapStyle;
import java.util.Arrays;
import java.util.List;

/**
 * Everything that differs from one league to another (docs/DESIGN.md section 2). Every league is
 * a 2 vs 2 between 4 players; the commands of each league are given by {@link ActionType}.
 */
public final class League {

    public static final int LEAGUE_COUNT = 3;

    private static final List<MapStyle> ALL_STYLES = Arrays.asList(MapStyle.values());

    private final int level;
    private final MapSpec mapSpec;

    private League(int level, MapSpec mapSpec) {
        this.level = level;
        this.mapSpec = mapSpec;
    }

    /**
     * The settings of a league. Map spec: width min and max (odd), height min and max, robots per
     * player, portals, map styles.
     */
    public static League of(int level) {
        switch (level) {
            case 1: // small arenas, no portals: MOVE / WAIT, attackers DASH
                return new League(1, new MapSpec(11, 13, 7, 9, 1, false, List.of(MapStyle.ARENA)));
            case 2: // every map style, portals, bigger maps: attackers BOMB and SWAP, painters DASH
                return new League(2, new MapSpec(13, 15, 8, 10, 1, true, ALL_STYLES));
            case 3: // 2 robots per player, biggest maps
                return new League(3, new MapSpec(17, 21, 12, 14, 2, true, ALL_STYLES));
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

    /** Rolling bombs come with the BOMB command. */
    public boolean hasBombs() {
        return ActionType.BOMB.isAvailableIn(level);
    }
}
