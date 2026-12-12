package com.codingame.game.lab;

import java.util.List;

/**
 * An in-process bot speaking the protocol of docs/DESIGN.md section 5: it gets the same input lines
 * as a CodinGame bot and answers one command line per robot. One instance per player and game.
 */
public interface LabBot {

    void init(List<String> initLines);

    List<String> turn(List<String> turnLines);
}
