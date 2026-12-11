package com.codingame.game.view;

import com.codingame.game.model.Point;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * For one turn: the time at which each square takes its new colour, and whether it pops
 * elastically (captured squares). The last scheduled time of a square wins.
 */
final class PaintSchedule {

    private final Map<Point, Double> times = new HashMap<>();
    private final Set<Point> elastic = new HashSet<>();

    void paintAt(Point p, double time) {
        times.put(p, time);
    }

    void paintElasticAt(Point p, double time) {
        times.put(p, time);
        elastic.add(p);
    }

    double timeOf(Point p, double defaultTime) {
        return times.getOrDefault(p, defaultTime);
    }

    boolean isElastic(Point p) {
        return elastic.contains(p);
    }
}
