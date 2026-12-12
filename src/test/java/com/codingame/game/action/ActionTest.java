package com.codingame.game.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ActionTest {

    private static final int LAST_LEAGUE = 3;

    @Test
    void parsesWait() throws InvalidAction {
        Action action = Action.parse("WAIT", 1);
        assertEquals(ActionType.WAIT, action.getType());
        assertNull(action.getMessage());
        assertEquals("WAIT", action.instruction());
    }

    @Test
    void parsesMoveWithDirection() throws InvalidAction {
        Action action = Action.parse("MOVE UP", 1);
        assertEquals(ActionType.MOVE, action.getType());
        assertEquals(Direction.UP, action.getDirection());
        assertNull(action.getTarget());
        assertEquals("MOVE UP", action.instruction());
    }

    @Test
    void parsesMoveWithCoordinates() throws InvalidAction {
        Action action = Action.parse("MOVE 12 7", 1);
        assertEquals(ActionType.MOVE, action.getType());
        assertNull(action.getDirection());
        assertEquals(Point.of(12, 7), action.getTarget());
        assertEquals("MOVE 12 7", action.instruction());
    }

    @Test
    void negativeCoordinatesAreAcceptedAndSimplyUnreachable() throws InvalidAction {
        assertEquals(Point.of(-1, 3), Action.parse("MOVE -1 3", 1).getTarget());
    }

    @Test
    void parsesPaint() throws InvalidAction {
        Action action = Action.parse("paint", 1);
        assertEquals(ActionType.PAINT, action.getType());
        assertNull(action.getDirection());
        assertEquals("PAINT", action.instruction());
        assertEquals("mine", Action.parse("PAINT mine", 1).getMessage());
    }

    @Test
    void parsesBomb() throws InvalidAction {
        Action action = Action.parse("BOMB left", 2);
        assertEquals(ActionType.BOMB, action.getType());
        assertEquals(Direction.LEFT, action.getDirection());
        assertEquals("BOMB LEFT", action.instruction());
    }

    @Test
    void bombTakesAnOptionalFuse() throws InvalidAction {
        assertEquals(Action.NO_FUSE, Action.parse("BOMB UP", 2).getFuse());
        Action fused = Action.parse("BOMB up 3 boom", 2);
        assertEquals(3, fused.getFuse());
        assertEquals("boom", fused.getMessage());
        assertEquals("BOMB UP 3", fused.instruction());
        Action message = Action.parse("BOMB UP go now", 2);
        assertEquals(Action.NO_FUSE, message.getFuse());
        assertEquals("go now", message.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOMB UP 0", "BOMB UP -2", "BOMB UP 1.5", "BOMB UP 3x", "BOMB UP 9999999999"})
    void invalidFusesAreRejected(String input) {
        InvalidAction error = assertThrows(InvalidAction.class, () -> Action.parse(input, 2));
        assertTrue(error.getMessage().contains("fuse"), error.getMessage());
    }

    @Test
    void bombIsInvalidInLeague1() {
        InvalidAction error = assertThrows(InvalidAction.class, () -> Action.parse("BOMB UP", 1));
        assertTrue(error.getMessage().contains("BOMB is not available in this league"), error.getMessage());
        assertTrue(error.getMessage().contains("WAIT, MOVE <direction>, MOVE <x> <y>, PAINT")
                && !error.getMessage().contains("BOMB <direction>"), error.getMessage());
    }

    @Test
    void keywordsAreCaseInsensitiveAndExtraSpacesTolerated() throws InvalidAction {
        Action action = Action.parse("  move   rIgHt  ", 1);
        assertEquals(Direction.RIGHT, action.getDirection());
        assertNull(action.getMessage());
    }

    @Test
    void textAfterTheParametersIsAMessage() throws InvalidAction {
        assertEquals("hello world", Action.parse("WAIT hello world", 1).getMessage());
        assertEquals("on my way", Action.parse("MOVE 3 4 on my way", 1).getMessage());
        assertEquals("go", Action.parse("MOVE DOWN go", 1).getMessage());
        assertEquals("pew", Action.parse("BOMB DOWN pew", 3).getMessage());
    }

    @Test
    void longMessagesAreTruncated() throws InvalidAction {
        String message = Action.parse("WAIT " + "x".repeat(100), 1).getMessage();
        assertEquals(Action.MAX_MESSAGE_LENGTH, message.length());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void emptyOutputIsInvalid(String input) {
        assertThrows(InvalidAction.class, () -> Action.parse(input, LAST_LEAGUE));
    }

    @Test
    void unknownCommandIsInvalidWithAClearMessage() {
        InvalidAction error = assertThrows(InvalidAction.class, () -> Action.parse("DANCE", LAST_LEAGUE));
        assertEquals("Unknown command 'DANCE'. Expected one of: WAIT, MOVE <direction>, MOVE <x> <y>, "
                + "PAINT, BOMB <direction> [fuse]", error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"MOVE", "MOVE NORTH", "MOVE 3", "MOVE 3 y", "MOVE x 3", "MOVE 1.5 2",
            "MOVE 99999999999 1", "BOMB", "BOMB 3 4", "BOMB NORTH"})
    void invalidParametersAreRejected(String input) {
        assertThrows(InvalidAction.class, () -> Action.parse(input, LAST_LEAGUE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PUSH UP", "PULL LEFT", "TELEPORT", "SHOOT UP"})
    void oldCommandsAreGone(String input) {
        assertThrows(InvalidAction.class, () -> Action.parse(input, LAST_LEAGUE));
    }
}
