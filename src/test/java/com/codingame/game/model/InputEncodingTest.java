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
    void enemyBombFuseIsHidden() {
        GameState state = state("a...");
        Bomb bomb = state.addBomb(3, Point.of(1, 0), Direction.RIGHT, 5);
        for (int reader = 0; reader < Rules.PLAYER_COUNT; reader++) {
            String[] line = bomb.toInputLine(reader).split(" ");
            String expected = Rules.sameTeam(reader, 3) ? "5" : String.valueOf(Rules.NO_FUSE);
            assertEquals(expected, line[line.length - 1], "fuse seen by player " + reader);
        }
    }

    @Test
    void robotLineGivesPositionStunAndCooldowns() {
        GameState state = state(
                "a...",
                "..D.");
        Robot robot = state.getRobot(9);
        robot.setStun(2);
        robot.setBombCooldown(4);
        robot.setDashCooldown(1);
        robot.setSwapCooldown(5);
        assertEquals("9 3 2 1 2 4 1 5", robot.toInputLine(0), "id owner x y stun bomb dash swap");
        assertEquals("9 0 2 1 2 4 1 5", robot.toInputLine(3));
    }

    @Test
    void relativeOwnersZeroAndTwoHaveTheReadersRole() {
        for (int reader = 0; reader < 4; reader++) {
            for (int owner = 0; owner < 4; owner++) {
                boolean sameRole = Role.of(reader) == Role.of(owner);
                assertEquals(sameRole, Rules.relativeOwner(reader, owner) % 2 == 0, reader + " reads " + owner);
            }
        }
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
    void teamOfAPlayerIsItsIndexModuloTwo() {
        assertEquals(0, Rules.team(2));
        assertEquals(1, Rules.team(3));
    }
}
