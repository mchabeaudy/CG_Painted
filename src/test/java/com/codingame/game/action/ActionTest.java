package com.codingame.game.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ActionTest {

    @Test
    void parsesMoveWithDirection() throws InvalidAction {
        Action action = Action.fromInput("MOVE UP");
        assertEquals(ActionType.MOVE, action.getType());
        assertEquals(Direction.UP, action.getDirection());
        assertNull(action.getTarget());
        assertNull(action.getMessage());
        assertEquals("MOVE UP", action.instruction());
    }

    @Test
    void parsesMoveWithCoordinates() throws InvalidAction {
        Action action = Action.fromInput("MOVE 12 7");
        assertEquals(ActionType.MOVE, action.getType());
        assertNull(action.getDirection());
        assertEquals(Point.of(12, 7), action.getTarget());
        assertEquals("MOVE 12 7", action.instruction());
    }

    @Test
    void negativeCoordinatesAreAcceptedAndSimplyUnreachable() throws InvalidAction {
        assertEquals(Point.of(-1, 3), Action.fromInput("MOVE -1 3").getTarget());
    }

    @Test
    void parsesPushPullTeleportWait() throws InvalidAction {
        assertEquals(Direction.LEFT, Action.fromInput("PUSH LEFT").getDirection());
        assertEquals(ActionType.PULL, Action.fromInput("PULL DOWN").getType());
        assertEquals(ActionType.TELEPORT, Action.fromInput("TELEPORT").getType());
        assertEquals(ActionType.WAIT, Action.fromInput("WAIT").getType());
    }

    @Test
    void isLenientWithCaseAndWhitespace() throws InvalidAction {
        Action action = Action.fromInput("  move   right ");
        assertEquals(Direction.RIGHT, action.getDirection());
        assertNull(action.getMessage());
    }

    @Test
    void keepsTrailingTextAsMessage() throws InvalidAction {
        assertEquals("hello world", Action.fromInput("MOVE UP hello world").getMessage());
        assertEquals("go", Action.fromInput("MOVE 3 4 go").getMessage());
        assertEquals("zzz", Action.fromInput("WAIT zzz").getMessage());
        assertEquals("beam me up", Action.fromInput("TELEPORT beam me up").getMessage());
        assertEquals("heave", Action.fromInput("PUSH DOWN heave").getMessage());
    }

    @Test
    void truncatesLongMessages() throws InvalidAction {
        String message = Action.fromInput("WAIT " + "a".repeat(100)).getMessage();
        assertEquals(Action.MAX_MESSAGE_LENGTH, message.length());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "JUMP", "MOVE", "MOVE NONE", "MOVE 3", "MOVE x 3", "MOVE 3 y", "PUSH",
            "PUSH NONE", "PULL 3 4", "MOVE 99999999999 1"})
    void rejectsInvalidInstructions(String input) {
        assertThrows(InvalidAction.class, () -> Action.fromInput(input));
    }
}
