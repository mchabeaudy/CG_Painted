package com.codingame.game.lab;

import java.util.ArrayList;
import java.util.List;

/**
 * Fairness probe: shows the wrapped bot the board through the map symmetry (and maps its commands
 * back). A team 1 bot wrapped this way sees exactly what the team 0 bot sees on a symmetric
 * position, so with deterministic bots any difference between the teams comes from the engine.
 */
public class MirrorBot implements LabBot {

    final LabBot inner;
    final boolean rotate;
    int width, height;

    public MirrorBot(LabBot inner, boolean rotate) {
        this.inner = inner;
        this.rotate = rotate;
    }

    int fx(int x) {
        return width - 1 - x;
    }

    int fy(int y) {
        return rotate ? height - 1 - y : y;
    }

    char dir(char d) {
        switch (d) {
            case 'L':
                return 'R';
            case 'R':
                return 'L';
            case 'U':
                return rotate ? 'D' : 'U';
            case 'D':
                return rotate ? 'U' : 'D';
            default:
                return d;
        }
    }

    @Override
    public void init(List<String> lines) {
        String[] wh = lines.get(1).trim().split("\\s+");
        width = Integer.parseInt(wh[0]);
        height = Integer.parseInt(wh[1]);
        List<String> out = new ArrayList<>(lines.subList(0, 4));
        for (int i = 4; i < lines.size(); i++) {
            int[] v = View.ints(lines.get(i));
            out.add(fx(v[0]) + " " + fy(v[1]) + " " + fx(v[2]) + " " + fy(v[3]));
        }
        inner.init(out);
    }

    @Override
    public List<String> turn(List<String> lines) {
        List<String> out = new ArrayList<>();
        int i = 0;
        out.add(lines.get(i++));
        out.add(lines.get(i++));
        String[] rows = new String[height];
        for (int y = 0; y < height; y++) {
            rows[fy(y)] = new StringBuilder(lines.get(i++)).reverse().toString();
        }
        out.addAll(List.of(rows));
        int rc = Integer.parseInt(lines.get(i).trim());
        out.add(lines.get(i++));
        for (int r = 0; r < rc; r++) {
            int[] v = View.ints(lines.get(i++));
            out.add(v[0] + " " + v[1] + " " + fx(v[2]) + " " + fy(v[3]) + " " + v[4] + " " + v[5]);
        }
        int bc = Integer.parseInt(lines.get(i).trim());
        out.add(lines.get(i++));
        for (int b = 0; b < bc; b++) {
            String[] p = lines.get(i++).trim().split("\\s+");
            out.add(p[0] + " " + p[1] + " " + fx(Integer.parseInt(p[2])) + " " + fy(Integer.parseInt(p[3])) + " "
                    + dir(p[4].charAt(0)) + " " + p[5]);
        }
        List<String> answer = new ArrayList<>();
        for (String command : inner.turn(out)) {
            String[] p = command.trim().split("\\s+");
            if (p.length >= 3 && p[0].equals("MOVE") && Character.isDigit(p[1].charAt(0))) {
                answer.add("MOVE " + fx(Integer.parseInt(p[1])) + " " + fy(Integer.parseInt(p[2])));
            } else if (p.length >= 2 && (p[0].equals("MOVE") || p[0].equals("BOMB"))) {
                String d = name(dir(p[1].charAt(0)));
                answer.add(p[0] + " " + d + (p.length >= 3 ? " " + p[2] : ""));
            } else {
                answer.add(command);
            }
        }
        return answer;
    }

    static String name(char d) {
        return d == 'L' ? "LEFT" : d == 'R' ? "RIGHT" : d == 'U' ? "UP" : "DOWN";
    }
}
