package com.codingame.game.lab;

import java.util.ArrayList;
import java.util.List;

/** Rule helpers the lab bots share, following the engine (cone of docs/DESIGN.md section 3). */
final class LabRules {

    /** Cone variant read from -Dtweak.cone (0 = the T of the rules, 1 = T plus the two squares beside the impact). */
    static final int CONE = Integer.getInteger("tweak.cone", 0);

    private LabRules() {
    }

    static List<Integer> cone(int p, int d, int width, int height, boolean[] wall) {
        List<Integer> list = new ArrayList<>(6);
        int x = p % width, y = p / width;
        int bx = x - View.DX[d], by = y - View.DY[d];
        add(list, x, y, width, height, wall);
        add(list, bx, by, width, height, wall);
        add(list, bx + View.DY[d], by + View.DX[d], width, height, wall);
        add(list, bx - View.DY[d], by - View.DX[d], width, height, wall);
        if (CONE == 1) {
            add(list, x + View.DY[d], y + View.DX[d], width, height, wall);
            add(list, x - View.DY[d], y - View.DX[d], width, height, wall);
        }
        return list;
    }

    private static void add(List<Integer> list, int x, int y, int width, int height, boolean[] wall) {
        if (x >= 0 && y >= 0 && x < width && y < height && !wall[y * width + x]) {
            list.add(y * width + x);
        }
    }
}
