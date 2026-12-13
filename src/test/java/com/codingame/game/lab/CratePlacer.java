package com.codingame.game.lab;

import com.codingame.game.map.GeneratedMap;
import com.codingame.game.model.Board;
import com.codingame.game.model.Direction;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Point;
import com.codingame.game.model.Robot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Crates variant (exp5): places {@code count} crates (count/2 symmetric pairs, so both teams are treated alike) on corridor
 * squares (2 walkable neighbours, never a dead end), at least 3 squares from every spawn, never on a portal, keeping the
 * non-crate squares connected.
 */
final class CratePlacer {

    private CratePlacer() {
    }

    static int place(GameState state, GeneratedMap map, int count, int hp, long seed) {
        Board b = state.getBoard();
        Set<Point> blocked = new HashSet<>();
        state.getPortals().forEach(p -> blocked.add(p.getPosition()));
        List<Point> cand = new ArrayList<>();
        for (Point p : b.points()) {
            if (!b.isWalkable(p) || blocked.contains(p) || map.mirror(p).equals(p)) {
                continue;
            }
            int n = 0;
            for (Direction d : Direction.values()) {
                n += b.isWalkable(p.add(d)) ? 1 : 0;
            }
            boolean nearSpawn = false;
            for (Robot r : state.getRobots()) {
                nearSpawn |= r.getPosition().manhattan(p) < 3;
            }
            boolean straight = n == 2 && b.isWalkable(p.add(Direction.LEFT)) == b.isWalkable(p.add(Direction.RIGHT));
            boolean mouth = false;
            if (n >= 3) { // next to a corridor square: a crate at the mouth of a corridor
                for (Direction d : Direction.values()) {
                    Point nb = p.add(d);
                    int nn = 0;
                    for (Direction e : Direction.values()) {
                        nn += b.isWalkable(nb.add(e)) ? 1 : 0;
                    }
                    mouth |= b.isWalkable(nb) && nn == 2;
                }
            }
            if ((straight || mouth && LabRules.CRATE_MOUTH) && !nearSpawn) {
                cand.add(p);
            }
        }
        Collections.shuffle(cand, new Random(seed * 7919 + 13));
        Set<Point> crates = new HashSet<>();
        int placed = 0;
        for (Point p : cand) {
            if (placed + 2 > count) {
                break;
            }
            Point q = map.mirror(p);
            if (crates.contains(p) || crates.contains(q) || !b.isWalkable(q) || blocked.contains(q) || q.manhattan(p) < 3) {
                continue;
            }
            int before = dist(b, crates, state);
            crates.add(p);
            crates.add(q);
            if (!connected(b, crates, state) || dist(b, crates, state) < before + LabRules.CRATE_DETOUR && !pocket(b, crates, state)) {
                crates.remove(p);
                crates.remove(q);
                continue;
            }
            state.placeCrate(p, hp);
            state.placeCrate(q, hp);
            placed += 2;
        }
        return placed;
    }

    /** Walking distance between the first robots of the two teams (large when cut). */
    static int dist(Board b, Set<Point> crates, GameState state) {
        Point from = state.getRobots().get(0).getPosition();
        Point to = state.getRobots().stream().filter(r -> r.getTeam() == 1).findFirst().get().getPosition();
        java.util.Map<Point, Integer> d = new java.util.HashMap<>();
        ArrayDeque<Point> q = new ArrayDeque<>();
        q.add(from);
        d.put(from, 0);
        while (!q.isEmpty()) {
            Point p = q.poll();
            for (Direction dir : Direction.values()) {
                Point n = p.add(dir);
                if (b.isWalkable(n) && !crates.contains(n) && !d.containsKey(n)) {
                    d.put(n, d.get(p) + 1);
                    q.add(n);
                }
            }
        }
        return d.getOrDefault(to, 999);
    }

    /** True when the crates seal at least 3 squares off the spawns' region. */
    static boolean pocket(Board b, Set<Point> crates, GameState state) {
        Set<Point> seen = new HashSet<>();
        ArrayDeque<Point> q = new ArrayDeque<>();
        Point s0 = state.getRobots().get(0).getPosition();
        q.add(s0);
        seen.add(s0);
        int total = 0;
        for (Point p : b.points()) {
            total += b.isWalkable(p) && !crates.contains(p) ? 1 : 0;
        }
        while (!q.isEmpty()) {
            Point p = q.poll();
            for (Direction d : Direction.values()) {
                Point n = p.add(d);
                if (b.isWalkable(n) && !crates.contains(n) && seen.add(n)) {
                    q.add(n);
                }
            }
        }
        return total - seen.size() >= 3;
    }

    /** True when the squares reachable from the spawns are at least -Dcrate.connected (default 1 = all) of the free squares. */
    static boolean connected(Board b, Set<Point> crates, GameState state) {
        Point start = state.getRobots().get(0).getPosition();
        int total = 0;
        for (Point p : b.points()) {
            if (b.isWalkable(p) && !crates.contains(p)) {
                total++;
            }
        }
        Set<Point> seen = new HashSet<>();
        ArrayDeque<Point> q = new ArrayDeque<>();
        q.add(start);
        seen.add(start);
        while (!q.isEmpty()) {
            Point p = q.poll();
            for (Direction d : Direction.values()) {
                Point n = p.add(d);
                if (b.isWalkable(n) && !crates.contains(n) && seen.add(n)) {
                    q.add(n);
                }
            }
        }
        for (Robot r : state.getRobots()) {
            if (!seen.contains(r.getPosition())) {
                return false;
            }
        }
        return seen.size() >= LabRules.CRATE_CONNECTED * total;
    }
}
