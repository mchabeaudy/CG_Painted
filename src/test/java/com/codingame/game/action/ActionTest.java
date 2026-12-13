package com.codingame.game.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import com.codingame.game.model.Role;
import com.codingame.game.model.Rules;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ActionTest {

    private static final int LAST_LEAGUE = 3;
    private static final Role P = Role.PAINTER;
    private static final Role A = Role.ATTACKER;

    @Test
    void parsesWait() throws InvalidAction {
        Action action = ActionParser.parse("WAIT", 1, A);
        assertEquals(ActionType.WAIT, action.getType());
        assertNull(action.getMessage());
        assertEquals("WAIT", action.instruction());
    }

    @Test
    void parsesMoveWithDirection() throws InvalidAction {
        Action action = ActionParser.parse("MOVE UP", 1, A);
        assertEquals(ActionType.MOVE, action.getType());
        assertEquals(Direction.UP, action.getDirection());
        assertNull(action.getTarget());
        assertEquals("MOVE UP", action.instruction());
    }

    @Test
    void parsesMoveWithCoordinates() throws InvalidAction {
        Action action = ActionParser.parse("MOVE 12 7", 1, A);
        assertEquals(ActionType.MOVE, action.getType());
        assertNull(action.getDirection());
        assertEquals(Point.of(12, 7), action.getTarget());
        assertEquals("MOVE 12 7", action.instruction());
    }

    @Test
    void negativeCoordinatesAreAcceptedAndSimplyUnreachable() throws InvalidAction {
        assertEquals(Point.of(-1, 3), ActionParser.parse("MOVE -1 3", 1, A).getTarget());
    }

    @Test
    void parsesDash() throws InvalidAction {
        Action action = ActionParser.parse("dash Down go", 1, A);
        assertEquals(ActionType.DASH, action.getType());
        assertEquals(Direction.DOWN, action.getDirection());
        assertEquals("DASH DOWN", action.instruction());
        assertEquals("go", action.getMessage());
    }

    @Test
    void parsesSwap() throws InvalidAction {
        Action action = ActionParser.parse("SWAP help", 2, A);
        assertEquals(ActionType.SWAP, action.getType());
        assertEquals("SWAP", action.instruction());
        assertEquals("help", action.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOMB UP", "SWAP"})
    void paintersCannotBombOrSwap(String input) throws InvalidAction {
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse(input, LAST_LEAGUE, P));
        assertTrue(error.getMessage().startsWith("a PAINTER cannot use " + input.split(" ")[0]), error.getMessage());
        assertTrue(error.getMessage().endsWith("Expected one of: WAIT, MOVE <direction>, MOVE <x> <y>, DASH <direction>"),
                error.getMessage());
        assertEquals(ActionType.MOVE, ActionParser.parse("MOVE 3 4", LAST_LEAGUE, P).getType());
        assertEquals(ActionType.WAIT, ActionParser.parse("WAIT", LAST_LEAGUE, P).getType());
    }

    @Test
    void paintersDashFromLeague2() throws InvalidAction {
        assertEquals(ActionType.DASH, ActionParser.parse("DASH LEFT", 2, P).getType());
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse("DASH LEFT", 1, P));
        assertTrue(error.getMessage().contains("DASH is not available in this league"), error.getMessage());
        assertTrue(error.getMessage().endsWith("Expected one of: WAIT, MOVE <direction>, MOVE <x> <y>"),
                error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"PAINT", "BARRIER UP", "HIT LEFT"})
    void paintAndTheLabCommandsAreGone(String input) {
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse(input, LAST_LEAGUE, A));
        assertTrue(error.getMessage().startsWith("Unknown command"), error.getMessage());
    }

    @Test
    void parsesBomb() throws InvalidAction {
        Action action = ActionParser.parse("BOMB left", 2, A);
        assertEquals(ActionType.BOMB, action.getType());
        assertEquals(Direction.LEFT, action.getDirection());
        assertEquals("BOMB LEFT", action.instruction());
    }

    @Test
    void bombTakesAnOptionalFuse() throws InvalidAction {
        assertEquals(Rules.NO_FUSE, ActionParser.parse("BOMB UP", 2, A).getFuse());
        Action fused = ActionParser.parse("BOMB up 3 boom", 2, A);
        assertEquals(3, fused.getFuse());
        assertEquals("boom", fused.getMessage());
        assertEquals("BOMB UP 3", fused.instruction());
        Action message = ActionParser.parse("BOMB UP go now", 2, A);
        assertEquals(Rules.NO_FUSE, message.getFuse());
        assertEquals("go now", message.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOMB UP 0", "BOMB UP -2", "BOMB UP 1.5", "BOMB UP 3x", "BOMB UP 9999999999"})
    void invalidFusesAreRejected(String input) {
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse(input, 2, A));
        assertTrue(error.getMessage().contains("fuse"), error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOMB UP", "SWAP"})
    void bombAndSwapAreInvalidInLeague1(String input) {
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse(input, 1, A));
        assertTrue(error.getMessage().contains(input.split(" ")[0] + " is not available in this league"),
                error.getMessage());
        assertTrue(error.getMessage().endsWith("Expected one of: WAIT, MOVE <direction>, MOVE <x> <y>, DASH <direction>"),
                error.getMessage());
    }

    @Test
    void keywordsAreCaseInsensitiveAndExtraSpacesTolerated() throws InvalidAction {
        Action action = ActionParser.parse("  move   rIgHt  ", 1, A);
        assertEquals(Direction.RIGHT, action.getDirection());
        assertNull(action.getMessage());
    }

    @Test
    void textAfterTheParametersIsAMessage() throws InvalidAction {
        assertEquals("hello world", ActionParser.parse("WAIT hello world", 1, A).getMessage());
        assertEquals("on my way", ActionParser.parse("MOVE 3 4 on my way", 1, A).getMessage());
        assertEquals("go", ActionParser.parse("MOVE DOWN go", 1, A).getMessage());
        assertEquals("pew", ActionParser.parse("BOMB DOWN pew", 3, A).getMessage());
    }

    @Test
    void longMessagesAreTruncated() throws InvalidAction {
        String message = ActionParser.parse("WAIT " + "x".repeat(100), 1, A).getMessage();
        assertEquals(Action.MAX_MESSAGE_LENGTH, message.length());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void emptyOutputIsInvalid(String input) {
        assertThrows(InvalidAction.class, () -> ActionParser.parse(input, LAST_LEAGUE, A));
    }

    @Test
    void unknownCommandIsInvalidWithAClearMessage() {
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse("DANCE", LAST_LEAGUE, A));
        assertEquals("Unknown command 'DANCE'. Expected one of: WAIT, MOVE <direction>, MOVE <x> <y>, "
                + "DASH <direction>, BOMB <direction> [fuse], SWAP", error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"MOVE", "MOVE NORTH", "MOVE 3", "MOVE 3 y", "MOVE x 3", "MOVE 1.5 2",
            "MOVE 99999999999 1", "BOMB", "BOMB 3 4", "BOMB NORTH", "DASH", "DASH 2", "DASH NORTH"})
    void invalidParametersAreRejected(String input) {
        assertThrows(InvalidAction.class, () -> ActionParser.parse(input, LAST_LEAGUE, A));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PUSH UP", "PULL LEFT", "TELEPORT", "SHOOT UP"})
    void oldCommandsAreGone(String input) {
        assertThrows(InvalidAction.class, () -> ActionParser.parse(input, LAST_LEAGUE, A));
    }
}
