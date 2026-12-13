package com.codingame.game.lab;

import java.util.Arrays;
import java.util.List;

/** Parsed protocol input (docs/DESIGN.md section 5), as arrays indexed by y * width + x. */
final class View {

    static final int[] DX = {-1, 1, 0, 0};
    static final int[] DY = {0, 0, -1, 1};
    static final String[] DIRS = {"LEFT", "RIGHT", "UP", "DOWN"};
    static final String DIR_CHARS = "LRUD";

    /** Columns of a robot line. */
    static final int ID = 0, OWNER = 1, X = 2, Y = 3, STUN = 4, BOMB_CD = 5, DASH_CD = 6, SWAP_CD = 7;

    int myId, myRole, width, height, cells, k;
    int[] portalExit;
    // turn
    int turn, myScore, oppScore;
    boolean[] wall;
    char[] owner;
    int[] occupant;
    /** id, owner (relative), x, y, stun, bomb cooldown, dash cooldown, swap cooldown. */
    int[][] robots;
    /** id, owner (relative), x, y, direction index (LRUD), fuse. */
    int[][] bombs;

    void init(List<String> lines) {
        myId = Integer.parseInt(lines.get(0).trim());
        myRole = Integer.parseInt(lines.get(1).trim());
        String[] wh = lines.get(2).trim().split("\\s+");
        width = Integer.parseInt(wh[0]);
        height = Integer.parseInt(wh[1]);
        k = Integer.parseInt(lines.get(3).trim());
        cells = width * height;
        int portals = Integer.parseInt(lines.get(4).trim());
        portalExit = new int[cells];
        Arrays.fill(portalExit, -1);
        for (int i = 0; i < portals; i++) {
            int[] v = ints(lines.get(5 + i));
            portalExit[v[1] * width + v[0]] = v[3] * width + v[2];
        }
    }

    void parse(List<String> lines) {
        int i = 0;
        turn = Integer.parseInt(lines.get(i++).trim());
        int[] s = ints(lines.get(i++));
        myScore = s[0];
        oppScore = s[1];
        wall = new boolean[cells];
        owner = new char[cells];
        for (int y = 0; y < height; y++) {
            String row = lines.get(i++);
            for (int x = 0; x < width; x++) {
                wall[y * width + x] = row.charAt(x) == '#';
                owner[y * width + x] = row.charAt(x);
            }
        }
        int rc = Integer.parseInt(lines.get(i++).trim());
        robots = new int[rc][];
        occupant = new int[cells];
        Arrays.fill(occupant, -1);
        for (int r = 0; r < rc; r++) {
            robots[r] = ints(lines.get(i++));
            occupant[robots[r][Y] * width + robots[r][X]] = r;
        }
        int bc = Integer.parseInt(lines.get(i++).trim());
        bombs = new int[bc][6];
        for (int b = 0; b < bc; b++) {
            String[] p = lines.get(i++).trim().split("\\s+");
            for (int j = 0; j < 6; j++) {
                bombs[b][j] = j == 4 ? DIR_CHARS.indexOf(p[j].charAt(0)) : Integer.parseInt(p[j]);
            }
        }
    }

    /** Relative owners 0 (me) and 2 (my counterpart) have my role, 1 and 3 the other one. */
    boolean isPainter(int[] robot) {
        return (robot[OWNER] % 2 == 0) == (myRole == 0);
    }

    static int[] ints(String line) {
        return Arrays.stream(line.trim().split("\\s+")).mapToInt(Integer::parseInt).toArray();
    }

    boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    boolean free(int x, int y) {
        return inside(x, y) && !wall[y * width + x];
    }
}
