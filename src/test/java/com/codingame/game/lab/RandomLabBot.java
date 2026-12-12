package com.codingame.game.lab;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Random moves, PAINT one turn out of three, a random bomb one turn out of ten (league 2+). */
public class RandomLabBot implements LabBot {

    final Random random;
    final boolean bombs;
    int k;

    public RandomLabBot(long seed, boolean bombs) {
        this.random = new Random(seed);
        this.bombs = bombs;
    }

    @Override
    public void init(List<String> initLines) {
        k = Integer.parseInt(initLines.get(2).trim());
    }

    @Override
    public List<String> turn(List<String> turnLines) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < k; i++) {
            int roll = random.nextInt(30);
            out.add(bombs && roll < 3 ? "BOMB " + View.DIRS[random.nextInt(4)]
                    : roll < 13 ? "PAINT" : "MOVE " + View.DIRS[random.nextInt(4)]);
        }
        return out;
    }
}
