package com.codingame.game.model;

import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Ownership in the inputs is relative to the reader. */
class InputEncodingTest {

    @Test
    void boardRowsShowTheTeamOfThePainter() {
        GameState state = state("0123#.");
        Board board = state.getBoard();
        assertEquals("0101#.", board.rowFor(0, 0));
        assertEquals("1010#.", board.rowFor(1, 0));
        assertEquals("0101#.", board.rowFor(2, 0));
        assertEquals("1010#.", board.rowFor(3, 0));
    }

    @Test
    void robotOwnerIsMeAllyCounterpartOrOtherEnemy() {
        GameState state = state("aAdD");
        String[][] expected = {
                // owners of robots 0 (player 0), 3 (player 1), 6 (player 2), 9 (player 3) for each reader
                {"0", "2", "1", "3"},
                {"2", "0", "3", "1"},
                {"1", "3", "0", "2"},
                {"3", "1", "2", "0"}};
        int[] ids = {0, 3, 6, 9};
        for (int reader = 0; reader < 4; reader++) {
            for (int i = 0; i < 4; i++) {
                assertEquals(expected[reader][i], state.getRobot(ids[i]).toInputLine(reader).split(" ")[1],
                        "reader " + reader + " robot " + ids[i]);
            }
        }
    }

    @Test
    void robotLineGivesPositionStunAndCooldown() {
        GameState state = state(
                "a...",
                "..A.");
        Robot robot = state.getRobot(3);
        robot.setStun(2);
        robot.setCooldown(4);
        assertEquals("3 2 2 1 2 4", robot.toInputLine(0));
        assertEquals("3 0 2 1 2 4", robot.toInputLine(1));
    }

    @Test
    void cellsAreEncodedForEachReader() {
        assertEquals('#', Cell.WALL.toInputChar(1));
        assertEquals('.', Cell.NEUTRAL.toInputChar(0));
        assertEquals('0', Cell.PLAYER1.toInputChar(3));
        assertEquals('1', Cell.PLAYER1.toInputChar(0));
        assertEquals('0', Cell.PLAYER2.toInputChar(0));
    }

    @Test
    void teamsAndRelativeOwners() {
        assertEquals(0, Rules.team(2));
        assertEquals(1, Rules.team(3));
        assertEquals(2, Rules.ally(0));
        assertEquals(1, Rules.ally(3));
        assertEquals(1, Rules.counterpart(0));
        assertEquals(2, Rules.counterpart(3));
    }
}
