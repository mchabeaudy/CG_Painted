package com.codingame.game.model;

import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.event.MoveEvent;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Step 2 of the turn: simultaneous movement and MOVE x y path finding. */
class MovementTest {

    private static Point position(GameState state, int robotId) {
        return state.getRobot(robotId).getPosition();
    }

    private static MoveEvent moveOf(TurnResult result, int robotId) {
        return result.getMoves().stream().filter(m -> m.getRobotId() == robotId).findFirst().orElseThrow();
    }

    @Test
    void robotMovesToAFreeSquareWithoutLeavingATrail() {
        GameState state = state("a...A");
        command(state, 0, "MOVE RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(1, 0), position(state, 0));
        MoveEvent move = moveOf(result, 0);
        assertFalse(move.isBlocked());
        assertEquals(Point.of(0, 0), move.getFrom());
        assertEquals(Point.of(1, 0), move.getTo());
        assertEquals(Cell.NEUTRAL, state.getBoard().get(Point.of(0, 0)), "moving leaves no trail");
    }

    @Test
    void wallsAndEdgesBlockTheRobot() {
        GameState state = state("a#..A");
        command(state, 0, "MOVE RIGHT");
        MoveEvent intoWall = moveOf(state.playTurn(1), 0);
        command(state, 0, "MOVE UP");
        MoveEvent intoEdge = moveOf(state.playTurn(2), 0);
        assertTrue(intoWall.isBlocked());
        assertTrue(intoEdge.isBlocked());
        assertEquals(Direction.UP, intoEdge.getDirection());
        assertEquals(Point.of(0, 0), intoEdge.getTo());
        assertEquals(Point.of(0, 0), position(state, 0));
        assertEquals(Direction.UP, state.getRobot(0).getFacing(), "the robot faces the obstacle");
    }

    @Test
    void robotsWantingTheSameSquareDoNotMove() {
        GameState state = state("a.A");
        command(state, 0, "MOVE RIGHT");
        command(state, 3, "MOVE LEFT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(0, 0), position(state, 0));
        assertEquals(Point.of(2, 0), position(state, 3));
        assertTrue(moveOf(result, 0).isBlocked());
        assertTrue(moveOf(result, 3).isBlocked());
    }

    @Test
    void robotsCannotSwapSquares() {
        GameState state = state("aA..");
        command(state, 0, "MOVE RIGHT");
        command(state, 3, "MOVE LEFT");
        state.playTurn(1);
        assertEquals(Point.of(0, 0), position(state, 0));
        assertEquals(Point.of(1, 0), position(state, 3));
    }

    @Test
    void robotCannotEnterTheSquareOfARobotThatStays() {
        GameState state = state("aA..");
        command(state, 0, "MOVE RIGHT");
        assertTrue(moveOf(state.playTurn(1), 0).isBlocked());
        assertEquals(Point.of(0, 0), position(state, 0));
    }

    @Test
    void aBlockedRobotBlocksTheRobotsBehindIt() {
        GameState state = state("abA.");
        command(state, 0, "MOVE RIGHT");
        command(state, 1, "MOVE RIGHT");
        TurnResult result = state.playTurn(1);
        assertTrue(moveOf(result, 0).isBlocked());
        assertTrue(moveOf(result, 1).isBlocked());
        assertEquals(Point.of(0, 0), position(state, 0));
        assertEquals(Point.of(1, 0), position(state, 1));
    }

    @Test
    void aConflictBlocksTheRobotsBehindTheLosers() {
        GameState state = state("ab.BA");
        command(state, 0, "MOVE RIGHT");
        command(state, 1, "MOVE RIGHT");
        command(state, 4, "MOVE LEFT");
        command(state, 3, "MOVE LEFT");
        state.playTurn(1);
        assertEquals(List.of(Point.of(0, 0), Point.of(1, 0), Point.of(3, 0), Point.of(4, 0)),
                List.of(position(state, 0), position(state, 1), position(state, 4), position(state, 3)));
    }

    @Test
    void robotsMoveInATrain() {
        GameState state = state("ab..A");
        command(state, 0, "MOVE RIGHT");
        command(state, 1, "MOVE RIGHT");
        state.playTurn(1);
        assertEquals(Point.of(1, 0), position(state, 0));
        assertEquals(Point.of(2, 0), position(state, 1));
    }

    @Test
    void stunnedRobotsIgnoreTheirCommand() {
        GameState state = state("a...A");
        state.getRobot(0).setStun(1);
        command(state, 0, "MOVE RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(0, 0), position(state, 0));
        assertTrue(result.getMoves().isEmpty());
        assertEquals(List.of(0), result.getStunnedRobotIds());
    }

    @Test
    void moveToCoordinatesFollowsAShortestPath() {
        GameState state = state(
                "a.#...",
                "..#...",
                ".....A");
        for (int turn = 1; turn <= 8; turn++) {
            command(state, 0, "MOVE 4 0");
            state.playTurn(turn);
        }
        assertEquals(Point.of(4, 0), position(state, 0));
    }

    @ParameterizedTest
    @CsvSource({"0 0, LEFT", "0 2, LEFT", "2 0, RIGHT", "2 2, RIGHT"})
    void moveToCoordinatesBreaksTiesLeftRightUpDownForTeam0(String target, Direction expected) {
        GameState state = state(
                "...",
                ".a.",
                "...",
                "..A");
        command(state, 0, "MOVE " + target);
        assertEquals(expected, moveOf(state.playTurn(1), 0).getDirection());
    }

    /** Team 1 uses the mirror image of team 0's order, so neither side is favoured. */
    @ParameterizedTest
    @CsvSource({"false, 2 0, RIGHT, 0 2, UP", "true, 2 0, RIGHT, 0 2, DOWN"})
    void team1BreaksTiesInTheMirroredOrder(boolean halfTurn, String around, Direction horizontal, String detour,
            Direction vertical) {
        GameState state = state(halfTurn,
                "a....",
                "..#..",
                "..A..",
                ".....");
        command(state, 3, "MOVE " + around);
        assertEquals(horizontal, moveOf(state.playTurn(1), 3).getDirection(), "around the wall above");
        state = state(halfTurn,
                "a....",
                ".....",
                ".#A..",
                ".....");
        command(state, 3, "MOVE " + detour);
        assertEquals(vertical, moveOf(state.playTurn(1), 3).getDirection(), "around the wall on the left");
    }

    @Test
    void moveToCoordinatesIgnoresRobots() {
        GameState state = state(
                "a.A..",
                ".....");
        command(state, 0, "MOVE 4 0");
        state.playTurn(1);
        command(state, 0, "MOVE 4 0");
        MoveEvent second = moveOf(state.playTurn(2), 0);
        assertEquals(Direction.RIGHT, second.getDirection(), "the path goes through the robot");
        assertTrue(second.isBlocked());
    }

    @Test
    void moveToAWallOutsideUnreachableOrOwnSquareDoesNothing() {
        GameState state = state("a.#.A");
        for (String target : new String[]{"MOVE 2 0", "MOVE 3 0", "MOVE 50 50", "MOVE -1 0", "MOVE 0 0"}) {
            command(state, 0, target);
            assertTrue(state.playTurn(1).getMoves().isEmpty(), target);
            assertEquals(Point.of(0, 0), position(state, 0), target);
        }
    }

    @Test
    void moveToCoordinatesUsesPortals() {
        GameState state = state("aP#P..A");
        command(state, 0, "MOVE 4 0");
        assertEquals(Direction.RIGHT, moveOf(state.playTurn(1), 0).getDirection());
        assertEquals(Point.of(3, 0), position(state, 0));
        command(state, 0, "MOVE 4 0");
        state.playTurn(2);
        assertEquals(Point.of(4, 0), position(state, 0));
    }

    @Test
    void moveToCoordinatesTakesAPortalWhenItIsShorter() {
        GameState state = state(
                ".P....P.",
                ".a......",
                ".......A");
        command(state, 0, "MOVE 7 0");
        assertEquals(Direction.UP, moveOf(state.playTurn(1), 0).getDirection());
    }
}
