package com.codingame.game.lab;

import java.util.ArrayList;
import java.util.List;

/** Never acts: WAIT for every robot (an idle painter still paints the square it stands on). */
final class IdleLabBot implements LabBot {

    private final View v = new View();

    @Override
    public void init(List<String> initLines) {
        v.init(initLines);
    }

    @Override
    public List<String> turn(List<String> turnLines) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < v.k; i++) {
            out.add("WAIT");
        }
        return out;
    }
}
