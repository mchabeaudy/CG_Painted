package com.codingame.game.action;

import static com.codingame.game.model.Role.ATTACKER;
import static com.codingame.game.model.Role.PAINTER;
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

/** Parsing of the players' output lines, and the commands of each league and role. */
class ActionTest {

    private static final int LAST_LEAGUE = 3;

    @Test
    void parsesWait() throws InvalidAction {
        Action action = ActionParser.parse("WAIT", 1, ATTACKER);
        assertEquals(ActionType.WAIT, action.getType());
        assertNull(action.getMessage());
        assertEquals("WAIT", action.instruction());
    }

    @Test
    void parsesMoveWithDirection() throws InvalidAction {
        Action action = ActionParser.parse("MOVE UP", 1, ATTACKER);
        assertEquals(ActionType.MOVE, action.getType());
        assertEquals(Direction.UP, action.getDirection());
        assertNull(action.getTarget());
        assertEquals("MOVE UP", action.instruction());
    }

    @Test
    void parsesMoveWithCoordinates() throws InvalidAction {
        Action action = ActionParser.parse("MOVE 12 7", 1, ATTACKER);
        assertEquals(ActionType.MOVE, action.getType());
        assertNull(action.getDirection());
        assertEquals(Point.of(12, 7), action.getTarget());
        assertEquals("MOVE 12 7", action.instruction());
    }

    @Test
    void negativeCoordinatesAreAcceptedAndSimplyUnreachable() throws InvalidAction {
        assertEquals(Point.of(-1, 3), ActionParser.parse("MOVE -1 3", 1, ATTACKER).getTarget());
    }

    @Test
    void parsesDash() throws InvalidAction {
        Action action = ActionParser.parse("dash Down go", 1, ATTACKER);
        assertEquals(ActionType.DASH, action.getType());
        assertEquals(Direction.DOWN, action.getDirection());
        assertEquals("DASH DOWN", action.instruction());
        assertEquals("go", action.getMessage());
    }

    @Test
    void parsesSwap() throws InvalidAction {
        Action action = ActionParser.parse("SWAP 1 help", 2, ATTACKER);
        assertEquals(ActionType.SWAP, action.getType());
        assertEquals("SWAP 1", action.instruction());
        assertEquals(1, action.getRobotId());
        assertEquals("help", action.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"SWAP", "SWAP help", "SWAP 1.5", "SWAP +1", "SWAP 2147483648", "SWAP -2147483649", "SWAP UP"})
    void swapNeedsARobotId(String input) {
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse(input, 2, ATTACKER));
        assertTrue(error.getMessage().endsWith("Expected SWAP <robotId> with the id of an ally painter robot"),
                error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOMB UP", "SWAP"})
    void paintersCannotBombOrSwap(String input) throws InvalidAction {
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse(input, LAST_LEAGUE, PAINTER));
        assertTrue(error.getMessage().startsWith("A painter cannot use " + input.split(" ")[0]), error.getMessage());
        assertTrue(error.getMessage().endsWith("Expected one of: WAIT, MOVE <dir>, MOVE <x> <y>, DASH <dir>"),
                error.getMessage());
        assertEquals(ActionType.MOVE, ActionParser.parse("MOVE 3 4", LAST_LEAGUE, PAINTER).getType());
        assertEquals(ActionType.WAIT, ActionParser.parse("WAIT", LAST_LEAGUE, PAINTER).getType());
    }

    @Test
    void paintersDashFromLeague2() throws InvalidAction {
        assertEquals(ActionType.DASH, ActionParser.parse("DASH LEFT", 2, PAINTER).getType());
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse("DASH LEFT", 1, PAINTER));
        assertTrue(error.getMessage().contains("DASH is not available in this league"), error.getMessage());
        assertTrue(error.getMessage().endsWith("Expected one of: WAIT, MOVE <dir>, MOVE <x> <y>"),
                error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"PAINT", "BARRIER UP", "HIT LEFT", "PUSH UP", "PULL LEFT", "TELEPORT", "SHOOT UP"})
    void commandsOfEarlierVersionsAreUnknown(String input) {
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse(input, LAST_LEAGUE, ATTACKER));
        assertTrue(error.getMessage().startsWith("Unknown command"), error.getMessage());
    }

    @Test
    void parsesBomb() throws InvalidAction {
        Action action = ActionParser.parse("BOMB left", 2, ATTACKER);
        assertEquals(ActionType.BOMB, action.getType());
        assertEquals(Direction.LEFT, action.getDirection());
        assertEquals("BOMB LEFT", action.instruction());
    }

    @Test
    void bombTakesAnOptionalFuse() throws InvalidAction {
        assertEquals(Rules.NO_FUSE, ActionParser.parse("BOMB UP", 2, ATTACKER).getFuse());
        Action fused = ActionParser.parse("BOMB up 3 boom", 2, ATTACKER);
        assertEquals(3, fused.getFuse());
        assertEquals("boom", fused.getMessage());
        assertEquals("BOMB UP 3", fused.instruction());
        Action message = ActionParser.parse("BOMB UP go now", 2, ATTACKER);
        assertEquals(Rules.NO_FUSE, message.getFuse());
        assertEquals("go now", message.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOMB UP 0", "BOMB UP -2", "BOMB UP +3", "BOMB UP 1.5", "BOMB UP 3x"})
    void wordThatIsNotAPositiveIntegerStartsTheMessage(String input) throws InvalidAction {
        Action action = ActionParser.parse(input, 2, ATTACKER);
        assertEquals(Rules.NO_FUSE, action.getFuse());
        assertEquals(input.split(" ")[2], action.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOMB UP 2147483648", "BOMB UP 9999999999", "BOMB UP 123456789012345678901234567890"})
    void fuseTooBigForAnIntIsInvalid(String input) {
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse(input, 2, ATTACKER));
        assertTrue(error.getMessage().contains("fuse"), error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOMB UP", "SWAP"})
    void bombAndSwapAreInvalidInLeague1(String input) {
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse(input, 1, ATTACKER));
        assertTrue(error.getMessage().contains(input.split(" ")[0] + " is not available in this league"),
                error.getMessage());
        assertTrue(error.getMessage().endsWith("Expected one of: WAIT, MOVE <dir>, MOVE <x> <y>, DASH <dir>"),
                error.getMessage());
    }

    @Test
    void keywordsAreCaseInsensitiveAndExtraSpacesTolerated() throws InvalidAction {
        Action action = ActionParser.parse("  move   rIgHt  ", 1, ATTACKER);
        assertEquals(Direction.RIGHT, action.getDirection());
        assertNull(action.getMessage());
    }

    @Test
    void textAfterTheParametersIsAMessage() throws InvalidAction {
        assertEquals("hello world", ActionParser.parse("WAIT hello world", 1, ATTACKER).getMessage());
        assertEquals("on my way", ActionParser.parse("MOVE 3 4 on my way", 1, ATTACKER).getMessage());
        assertEquals("go", ActionParser.parse("MOVE DOWN go", 1, ATTACKER).getMessage());
        assertEquals("pew", ActionParser.parse("BOMB DOWN pew", 3, ATTACKER).getMessage());
    }

    @Test
    void longMessagesAreTruncated() throws InvalidAction {
        String message = ActionParser.parse("WAIT " + "x".repeat(100), 1, ATTACKER).getMessage();
        assertEquals(Action.MAX_MESSAGE_LENGTH, message.length());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void emptyOutputIsInvalid(String input) {
        assertThrows(InvalidAction.class, () -> ActionParser.parse(input, LAST_LEAGUE, ATTACKER));
    }

    @Test
    void unknownCommandIsInvalidWithAClearMessage() {
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse("DANCE", LAST_LEAGUE, ATTACKER));
        assertEquals("Unknown command 'DANCE'. Expected one of: WAIT, MOVE <dir>, MOVE <x> <y>, "
                + "DASH <dir>, BOMB <dir> [fuse], SWAP <robotId>", error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"MOVE", "MOVE NORTH", "MOVE 3", "MOVE 3 y", "MOVE x 3", "MOVE 1.5 2",
            "MOVE 99999999999 1", "BOMB", "BOMB 3 4", "BOMB NORTH", "DASH", "DASH 2", "DASH NORTH"})
    void invalidParametersAreRejected(String input) {
        assertThrows(InvalidAction.class, () -> ActionParser.parse(input, LAST_LEAGUE, ATTACKER));
    }
}
