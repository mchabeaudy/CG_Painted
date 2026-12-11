package com.codingame.game;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Everything that differs from one league to another.
 */
public final class League {

    /** Starting setup of one robot. */
    public static final class RobotSpec {

        public final int id;
        public final int playerIndex;
        public final int initiative;
        public final Point start;

        RobotSpec(int id, int playerIndex, int initiative, int x, int y) {
            this.id = id;
            this.playerIndex = playerIndex;
            this.initiative = initiative;
            this.start = Point.of(x, y);
        }

        /** Robots of the left team look right at the beginning, and the other way round. */
        public Direction initialFacing(int boardWidth) {
            return start.getX() < boardWidth / 2 ? Direction.RIGHT : Direction.LEFT;
        }
    }

    private final int level;
    private final int width;
    private final int height;
    /** Team of each player, indexed by player index. */
    private final int[] playerTeams;
    private final List<RobotSpec> robots;
    private final boolean walls;
    private final boolean specialElements;

    private League(int level, int width, int height, int[] playerTeams, boolean walls, boolean specialElements,
            RobotSpec... robots) {
        this.level = level;
        this.width = width;
        this.height = height;
        this.playerTeams = playerTeams;
        this.walls = walls;
        this.specialElements = specialElements;
        this.robots = Collections.unmodifiableList(Arrays.asList(robots));
    }

    public static League of(int level) {
        switch (level) {
            case 1:
                // Wood: 1 robot each, open 15x15 board
                return new League(1, 15, 15, new int[]{1, 2}, false, false,
                        new RobotSpec(1, 0, 1, 2, 7),
                        new RobotSpec(2, 1, 2, 12, 7));
            case 2:
            case 3:
                // 2 robots each, walls; teleports and boxes from level 3
                return new League(level, 24, 19, new int[]{1, 2}, true, level == 3,
                        new RobotSpec(1, 0, 1, 2, 8),
                        new RobotSpec(2, 0, 4, 2, 10),
                        new RobotSpec(3, 1, 2, 21, 8),
                        new RobotSpec(4, 1, 3, 21, 10));
            case 4:
                // 2 vs 2: players 0 and 1 are team 1, players 2 and 3 are team 2
                return new League(4, 24, 19, new int[]{1, 1, 2, 2}, true, true,
                        new RobotSpec(1, 0, 1, 1, 8),
                        new RobotSpec(2, 0, 8, 3, 8),
                        new RobotSpec(3, 1, 2, 1, 10),
                        new RobotSpec(4, 1, 7, 3, 10),
                        new RobotSpec(5, 2, 3, 20, 8),
                        new RobotSpec(6, 2, 6, 22, 8),
                        new RobotSpec(7, 3, 4, 20, 10),
                        new RobotSpec(8, 3, 5, 22, 10));
            default:
                throw new IllegalArgumentException("League " + level + " has not been implemented");
        }
    }

    public int getLevel() {
        return level;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public int getPlayerCount() {
        return playerTeams.length;
    }

    public int teamOf(int playerIndex) {
        return playerTeams[playerIndex];
    }

    public int robotsPerPlayer() {
        return robots.size() / playerTeams.length;
    }

    public List<RobotSpec> getRobots() {
        return robots;
    }

    public boolean hasWalls() {
        return walls;
    }

    /** Whether teleports and boxes may be generated. */
    public boolean hasSpecialElements() {
        return specialElements;
    }
}
