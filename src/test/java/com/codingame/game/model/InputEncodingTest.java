package com.codingame.game.model;

import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Ownership in the inputs is relative to the reader: 0 is you, 1 is your opponent. */
class InputEncodingTest {

    @Test
    void boardRowsAreRelativeToTheReader() {
        GameState state = state("01#.a.A");
        Board board = state.getBoard();
        assertEquals("01#....", board.rowFor(0, 0));
        assertEquals("10#....", board.rowFor(1, 0));
    }

    @Test
    void robotLinesAreRelativeToTheReader() {
        GameState state = state(
                "a...",
                "..A.");
        Robot robot = state.getRobot(3);
        robot.setStun(2);
        robot.setCooldown(4);
        assertEquals("3 1 2 1 2 4", robot.toInputLine(0));
        assertEquals("3 0 2 1 2 4", robot.toInputLine(1));
    }

    @Test
    void cellsAreEncodedForEachReader() {
        assertEquals('#', Cell.WALL.toInputChar(1));
        assertEquals('.', Cell.NEUTRAL.toInputChar(0));
        assertEquals('0', Cell.PLAYER1.toInputChar(1));
        assertEquals('1', Cell.PLAYER1.toInputChar(0));
        assertEquals('0', Cell.PLAYER0.toInputChar(0));
    }
}
