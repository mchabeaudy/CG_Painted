package com.codingame.game.model.event;

import com.codingame.game.model.Point;
import java.util.List;
import java.util.stream.Collectors;

/**
 * A player enclosed an area and captured it. The squares are grouped in waves by distance from
 * the border of the area touching the player's paint, for a wave animation.
 */
public final class Capture {

    private final int player;
    private final List<List<Point>> waves;
    private final int size;

    public Capture(int player, List<List<Point>> waves) {
        this.player = player;
        this.waves = waves.stream().map(List::copyOf).collect(Collectors.toUnmodifiableList());
        this.size = waves.stream().mapToInt(List::size).sum();
    }

    public int getPlayer() {
        return player;
    }

    /** waves.get(0) touches the player's paint, then each wave is one step further inside. Never empty. */
    public List<List<Point>> getWaves() {
        return waves;
    }

    /** Number of squares captured. */
    public int getSize() {
        return size;
    }
}
