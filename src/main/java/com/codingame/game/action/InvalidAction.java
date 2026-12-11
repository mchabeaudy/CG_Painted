package com.codingame.game.action;

/** A player output line that is not a valid command. The message explains what is wrong. */
public class InvalidAction extends Exception {

    public InvalidAction(String message) {
        super(message);
    }
}
