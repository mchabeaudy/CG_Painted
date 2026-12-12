package com.codingame.game.model;

import java.util.ArrayList;
import java.util.List;

/** The grid of squares. (0,0) is the upper left corner. */
public final class Board {

    private final int width;
    private final int height;
    private final Cell[][] cells;

    /** Board of neutral squares and walls ({@code walls[y][x]}). */
    public Board(boolean[][] walls) {
        this.height = walls.length;
        this.width = walls[0].length;
        this.cells = new Cell[height][width];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                cells[y][x] = walls[y][x] ? Cell.WALL : Cell.NEUTRAL;
            }
        }
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public boolean inBounds(Point p) {
        return p.getX() >= 0 && p.getY() >= 0 && p.getX() < width && p.getY() < height;
    }

    /** Cell of a square inside the board. */
    public Cell get(Point p) {
        return cells[p.getY()][p.getX()];
    }

    /** Paints a square inside the board. */
    public void set(Point p, Cell cell) {
        cells[p.getY()][p.getX()] = cell;
    }

    /** Whether a robot can stand on this square: inside the board and not a wall. */
    public boolean isWalkable(Point p) {
        return inBounds(p) && get(p) != Cell.WALL;
    }

    /** Number of squares painted by the team (both of its players). */
    public int teamScore(int team) {
        int score = 0;
        for (Cell[] row : cells) {
            for (Cell cell : row) {
                if (cell.isOwnedByTeam(team)) {
                    score++;
                }
            }
        }
        return score;
    }

    /** Number of squares painted by the player. */
    public int score(int player) {
        int score = 0;
        for (Cell[] row : cells) {
            for (Cell cell : row) {
                if (cell.isOwnedBy(player)) {
                    score++;
                }
            }
        }
        return score;
    }

    /** Number of non-wall squares. */
    public int paintableCount() {
        int count = 0;
        for (Cell[] row : cells) {
            for (Cell cell : row) {
                if (cell.isPaintable()) {
                    count++;
                }
            }
        }
        return count;
    }

    /** Every square of the board, row after row. */
    public List<Point> points() {
        List<Point> points = new ArrayList<>(width * height);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                points.add(Point.of(x, y));
            }
        }
        return points;
    }

    /** Walkable neighbours of a square. */
    public List<Point> walkableNeighbours(Point p) {
        List<Point> neighbours = new ArrayList<>(4);
        for (Direction d : Direction.values()) {
            Point next = p.add(d);
            if (isWalkable(next)) {
                neighbours.add(next);
            }
        }
        return neighbours;
    }

    /** One row as sent to the given player (see {@link Cell#toInputChar(int)}). */
    public String rowFor(int reader, int y) {
        StringBuilder sb = new StringBuilder(width);
        for (Cell cell : cells[y]) {
            sb.append(cell.toInputChar(reader));
        }
        return sb.toString();
    }

    /** A copy of the cells, to compare the board before and after a turn. */
    Cell[][] snapshot() {
        Cell[][] copy = new Cell[height][];
        for (int y = 0; y < height; y++) {
            copy[y] = cells[y].clone();
        }
        return copy;
    }
}
