package com.codingame.game.view;

import com.codingame.game.model.Point;

/**
 * Geometry of the board in pixels, relative to the board group: {@code columns} x {@code rows}
 * squares of {@code tile} pixels.
 */
record Grid(int tile, int columns, int rows) {

    /** Size in pixels of the square art files (paint splats, floor tiles...). */
    static final int ART_SIZE = 96;
    /** Size in pixels of the ring art file. */
    static final int RING_ART_SIZE = 128;

    /** A position in pixels. */
    record Pixel(int x, int y) {
    }

    int width() {
        return tile * columns;
    }

    int height() {
        return tile * rows;
    }

    int centerX(int x) {
        return x * tile + tile / 2;
    }

    int centerY(int y) {
        return y * tile + tile / 2;
    }

    /** Center of the square {@code p}. */
    Pixel center(Point p) {
        return new Pixel(centerX(p.getX()), centerY(p.getY()));
    }
}
