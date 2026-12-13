package com.codingame.game.lab;

import com.codingame.game.model.Rules;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * What a player writes in the first hour (docs/lab/exp6, complexity): the painter walks to the closest square
 * not painted by its team (MOVE x y, the referee finds the path); the attacker dashes at the enemy painter when
 * it is in line and in range, otherwise (league 2+) rolls a bomb, without fuse, along its longest free line,
 * otherwise walks to the enemy painter. No SWAP, no dodging, no prediction. Lab name: minimal.
 */
final class MinimalLabBot implements LabBot {

    private final View v = new View();
    private final int level;

    MinimalLabBot(int level) {
        this.level = level;
    }

    @Override
    public void init(List<String> lines) {
        v.init(lines);
    }

    @Override
    public List<String> turn(List<String> lines) {
        v.parse(lines);
        List<String> out = new ArrayList<>();
        for (int[] r : v.robots) {
            if (r[View.OWNER] == 0) {
                out.add(v.myRole == 0 ? paint(r) : attack(r));
            }
        }
        return out;
    }

    private String paint(int[] r) {
        int start = r[View.Y] * v.width + r[View.X];
        int[] seen = new int[v.cells];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        queue.add(start);
        seen[start] = 1;
        while (!queue.isEmpty()) {
            int c = queue.poll();
            if (v.owner[c] != '0') {
                return "MOVE " + c % v.width + " " + c / v.width;
            }
            for (int d = 0; d < 4; d++) {
                int x = c % v.width + View.DX[d], y = c / v.width + View.DY[d];
                if (v.free(x, y) && seen[y * v.width + x] == 0) {
                    seen[y * v.width + x] = 1;
                    queue.add(y * v.width + x);
                }
            }
        }
        return "WAIT";
    }

    private String attack(int[] r) {
        int[] target = null;
        for (int[] o : v.robots) {
            if (o[View.OWNER] == 3 && (target == null || dist(r, o) < dist(r, target))) {
                target = o;
            }
        }
        if (target != null && r[View.DASH_CD] == 0) {
            for (int d = 0; d < 4; d++) {
                int x = r[View.X], y = r[View.Y];
                for (int n = 1; n <= Rules.DASH_RANGE; n++) {
                    x += View.DX[d];
                    y += View.DY[d];
                    if (!v.free(x, y)) {
                        break;
                    }
                    int occ = v.occupant[y * v.width + x];
                    if (occ >= 0) {
                        if (v.robots[occ] == target) {
                            return "DASH " + View.DIRS[d];
                        }
                        break;
                    }
                }
            }
        }
        if (level >= 2 && r[View.BOMB_CD] == 0) {
            int best = -1, bestLen = 2;
            for (int d = 0; d < 4; d++) {
                int len = 0, x = r[View.X] + View.DX[d], y = r[View.Y] + View.DY[d];
                while (v.free(x, y)) {
                    len++;
                    x += View.DX[d];
                    y += View.DY[d];
                }
                if (len > bestLen) {
                    best = d;
                    bestLen = len;
                }
            }
            if (best >= 0) {
                return "BOMB " + View.DIRS[best];
            }
        }
        return target == null ? "WAIT" : "MOVE " + target[View.X] + " " + target[View.Y];
    }

    private static int dist(int[] a, int[] b) {
        return Math.abs(a[View.X] - b[View.X]) + Math.abs(a[View.Y] - b[View.Y]);
    }
}
