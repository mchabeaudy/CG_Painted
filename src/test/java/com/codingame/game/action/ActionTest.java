package com.codingame.game.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import com.codingame.game.model.Rules;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ActionTest {

    private static final int LAST_LEAGUE = 3;

    @Test
    void parsesWait() throws InvalidAction {
        Action action = ActionParser.parse("WAIT", 1);
        assertEquals(ActionType.WAIT, action.getType());
        assertNull(action.getMessage());
        assertEquals("WAIT", action.instruction());
    }

    @Test
    void parsesMoveWithDirection() throws InvalidAction {
        Action action = ActionParser.parse("MOVE UP", 1);
        assertEquals(ActionType.MOVE, action.getType());
        assertEquals(Direction.UP, action.getDirection());
        assertNull(action.getTarget());
        assertEquals("MOVE UP", action.instruction());
    }

    @Test
    void parsesMoveWithCoordinates() throws InvalidAction {
        Action action = ActionParser.parse("MOVE 12 7", 1);
        assertEquals(ActionType.MOVE, action.getType());
        assertNull(action.getDirection());
        assertEquals(Point.of(12, 7), action.getTarget());
        assertEquals("MOVE 12 7", action.instruction());
    }

    @Test
    void negativeCoordinatesAreAcceptedAndSimplyUnreachable() throws InvalidAction {
        assertEquals(Point.of(-1, 3), ActionParser.parse("MOVE -1 3", 1).getTarget());
    }

    @Test
    void parsesPaint() throws InvalidAction {
        Action action = ActionParser.parse("paint", 1);
        assertEquals(ActionType.PAINT, action.getType());
        assertNull(action.getDirection());
        assertEquals("PAINT", action.instruction());
        assertEquals("mine", ActionParser.parse("PAINT mine", 1).getMessage());
    }

    @Test
    void parsesBomb() throws InvalidAction {
        Action action = ActionParser.parse("BOMB left", 2);
        assertEquals(ActionType.BOMB, action.getType());
        assertEquals(Direction.LEFT, action.getDirection());
        assertEquals("BOMB LEFT", action.instruction());
    }

    @Test
    void bombTakesAnOptionalFuse() throws InvalidAction {
        assertEquals(Rules.NO_FUSE, ActionParser.parse("BOMB UP", 2).getFuse());
        Action fused = ActionParser.parse("BOMB up 3 boom", 2);
        assertEquals(3, fused.getFuse());
        assertEquals("boom", fused.getMessage());
        assertEquals("BOMB UP 3", fused.instruction());
        Action message = ActionParser.parse("BOMB UP go now", 2);
        assertEquals(Rules.NO_FUSE, message.getFuse());
        assertEquals("go now", message.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOMB UP 0", "BOMB UP -2", "BOMB UP 1.5", "BOMB UP 3x", "BOMB UP 9999999999"})
    void invalidFusesAreRejected(String input) {
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse(input, 2));
        assertTrue(error.getMessage().contains("fuse"), error.getMessage());
    }

    @Test
    void bombIsInvalidInLeague1() {
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse("BOMB UP", 1));
        assertTrue(error.getMessage().contains("BOMB is not available in this league"), error.getMessage());
        assertTrue(error.getMessage().contains("WAIT, MOVE <direction>, MOVE <x> <y>, PAINT")
                && !error.getMessage().contains("BOMB <direction>"), error.getMessage());
    }

    @Test
    void keywordsAreCaseInsensitiveAndExtraSpacesTolerated() throws InvalidAction {
        Action action = ActionParser.parse("  move   rIgHt  ", 1);
        assertEquals(Direction.RIGHT, action.getDirection());
        assertNull(action.getMessage());
    }

    @Test
    void textAfterTheParametersIsAMessage() throws InvalidAction {
        assertEquals("hello world", ActionParser.parse("WAIT hello world", 1).getMessage());
        assertEquals("on my way", ActionParser.parse("MOVE 3 4 on my way", 1).getMessage());
        assertEquals("go", ActionParser.parse("MOVE DOWN go", 1).getMessage());
        assertEquals("pew", ActionParser.parse("BOMB DOWN pew", 3).getMessage());
    }

    @Test
    void longMessagesAreTruncated() throws InvalidAction {
        String message = ActionParser.parse("WAIT " + "x".repeat(100), 1).getMessage();
        assertEquals(Action.MAX_MESSAGE_LENGTH, message.length());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void emptyOutputIsInvalid(String input) {
        assertThrows(InvalidAction.class, () -> ActionParser.parse(input, LAST_LEAGUE));
    }

    @Test
    void unknownCommandIsInvalidWithAClearMessage() {
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse("DANCE", LAST_LEAGUE));
        assertEquals("Unknown command 'DANCE'. Expected one of: WAIT, MOVE <direction>, MOVE <x> <y>, "
                + "PAINT, BOMB <direction> [fuse]", error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"MOVE", "MOVE NORTH", "MOVE 3", "MOVE 3 y", "MOVE x 3", "MOVE 1.5 2",
            "MOVE 99999999999 1", "BOMB", "BOMB 3 4", "BOMB NORTH"})
    void invalidParametersAreRejected(String input) {
        assertThrows(InvalidAction.class, () -> ActionParser.parse(input, LAST_LEAGUE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PUSH UP", "PULL LEFT", "TELEPORT", "SHOOT UP"})
    void oldCommandsAreGone(String input) {
        assertThrows(InvalidAction.class, () -> ActionParser.parse(input, LAST_LEAGUE));
    }
}
