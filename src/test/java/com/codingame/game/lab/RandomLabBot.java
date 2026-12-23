package com.codingame.game.lab;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Random moves; an attacker dashes one turn out of ten and, from league 2, bombs or swaps sometimes. */
public class RandomLabBot implements LabBot {

    final Random random;
    final int level;
    final View v = new View();

    public RandomLabBot(long seed, int level) {
        this.random = new Random(seed);
        this.level = level;
    }

    @Override
    public void init(List<String> initLines) {
        v.init(initLines);
    }

    @Override
    public List<String> turn(List<String> turnLines) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < v.k; i++) {
            int roll = random.nextInt(30);
            String dir = View.DIRS[random.nextInt(4)];
            if (v.myRole == 1 && roll < 3) {
                out.add("DASH " + dir);
            } else if (v.myRole == 1 && level >= 2 && roll < 6) {
                out.add("BOMB " + dir);
            } else if (v.myRole == 1 && level >= 2 && roll < 7) {
                out.add("SWAP " + ((v.myId ^ 2) * v.k + random.nextInt(v.k)));
            } else {
                out.add(roll < 10 ? "WAIT" : "MOVE " + dir);
            }
        }
        return out;
    }
}
