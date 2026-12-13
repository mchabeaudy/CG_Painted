package com.codingame.game.view;

import com.codingame.game.model.Point;
import java.util.HashMap;
import java.util.Map;

/** For one turn: the time at which each square takes its new colour. The last scheduled time of a square wins. */
final class PaintSchedule {

    private final Map<Point, Double> times = new HashMap<>();

    void paintAt(Point p, double time) {
        times.put(p, time);
    }

    double timeOf(Point p, double defaultTime) {
        return times.getOrDefault(p, defaultTime);
    }
}
