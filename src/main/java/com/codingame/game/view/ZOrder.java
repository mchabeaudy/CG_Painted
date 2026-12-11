package com.codingame.game.view;

/** Z indexes of the layers, inside the board group and in the whole viewer. */
final class ZOrder {

    // ------------------------------------------------------- inside the board
    static final int GROUND = 0;
    static final int PAINT = 1;
    static final int SPLASH = 2;
    static final int PORTAL = 3;
    static final int BOMB = 4;
    static final int ROBOT = 5;
    static final int FX = 6;
    static final int FLASH = 7;
    static final int TEXT = 8;
    static final int DEBUG = 9;

    // ------------------------------------------------------- in the viewer
    static final int BOARD = 1;
    static final int HUD = 2;

    private ZOrder() {
    }
}
