package com.codingame.game.model.event;

import com.codingame.game.model.Point;
import java.util.List;
import java.util.Map;

/**
 * A player crashed (timeout, invalid command...): its robots were removed from the board. Its
 * paint stays and still counts for its team.
 */
public final class Crash {

    private final int player;
    private final Map<Integer, Point> robots;

    /** @param robots position of each removed robot, by id */
    public Crash(int player, Map<Integer, Point> robots) {
        this.player = player;
        this.robots = Map.copyOf(robots);
    }

    public int getPlayer() {
        return player;
    }

    /** Last position of each removed robot, by id. */
    public Map<Integer, Point> getRobots() {
        return robots;
    }

    public List<Integer> getRobotIds() {
        return robots.keySet().stream().sorted().toList();
    }
}
