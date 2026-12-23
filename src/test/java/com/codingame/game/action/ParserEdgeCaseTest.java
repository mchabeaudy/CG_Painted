package com.codingame.game.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import com.codingame.game.model.Role;
import com.codingame.game.model.Rules;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Edge cases of the command parser against the statement ("Keywords are case-insensitive. Any text
 * after the command is displayed above the robot (max 40 characters)", invalid commands crash, the
 * fuse is the third word when it is a positive integer without sign), plus a fuzz: any line either parses or
 * throws {@link InvalidAction}, never anything else.
 */
class ParserEdgeCaseTest {

    private static final Role P = Role.PAINTER;
    private static final Role A = Role.ATTACKER;

    // ------------------------------------------------------------------ whitespace and case

    @Test
    void tabsAndMixedWhitespaceSeparateTheWords() throws InvalidAction {
        Action action = ActionParser.parse("\tMOVE\t \t3   \t 4\t", 1, A);
        assertEquals(Point.of(3, 4), action.getTarget());
        assertNull(action.getMessage());
    }

    @Test
    void trailingCarriageReturnIsIgnored() throws InvalidAction {
        Action action = ActionParser.parse("MOVE UP\r", 1, P);
        assertEquals(Direction.UP, action.getDirection());
        assertNull(action.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"wait", "Wait", "wAiT", "WAIT"})
    void keywordCaseDoesNotMatter(String keyword) throws InvalidAction {
        assertEquals(ActionType.WAIT, ActionParser.parse(keyword, 1, P).getType());
    }

    @ParameterizedTest
    @ValueSource(strings = {"up", "Up", "uP", "UP"})
    void directionCaseDoesNotMatter(String direction) throws InvalidAction {
        assertEquals(Direction.UP, ActionParser.parse("DASH " + direction, 1, A).getDirection());
        assertEquals(Direction.UP, ActionParser.parse("bomb " + direction + " 2", 2, A).getDirection());
    }

    @ParameterizedTest
    @ValueSource(strings = {"MOVEUP", "MOVE_UP", "WAITING", "MOVE U", "DASH R", "BOMB L", "SWAPS"})
    void gluedOrAbbreviatedWordsAreInvalid(String input) {
        assertThrows(InvalidAction.class, () -> ActionParser.parse(input, 3, A));
    }

    // ------------------------------------------------------------------ messages

    @Test
    void messageWordsAreKeptAfterEveryCommand() throws InvalidAction {
        assertEquals("a b", ActionParser.parse("SWAP 0 a b", 2, A).getMessage());
        assertEquals("7", ActionParser.parse("SWAP 1 7", 2, A).getMessage());
        assertEquals("3 4", ActionParser.parse("MOVE LEFT 3 4", 1, P).getMessage());
        assertEquals("5", ActionParser.parse("MOVE 1 2 5", 1, P).getMessage());
        assertEquals("7", ActionParser.parse("DASH UP 7", 1, A).getMessage(), "DASH has no numeric parameter");
        assertEquals("x", ActionParser.parse("BOMB UP 3 x", 2, A).getMessage());
    }

    @Test
    void messageIsNeverLongerThanFortyCharacters() throws InvalidAction {
        for (int length = 0; length < 120; length++) {
            String message = ActionParser.parse("MOVE 1 1 " + "m".repeat(length + 1), 1, A).getMessage();
            assertTrue(message.length() <= Action.MAX_MESSAGE_LENGTH, "length " + message.length());
        }
    }

    @Test
    void truncationNeverCutsACharacterInHalf() throws InvalidAction {
        // "Any text after the command is displayed above the robot (max 40 characters)"
        String message = ActionParser.parse("WAIT " + "a".repeat(39) + "\uD83D\uDE00", 1, A).getMessage();
        assertFalse(Character.isHighSurrogate(message.charAt(message.length() - 1)), "message ends with half an emoji");
        assertTrue(message.codePointCount(0, message.length()) <= Action.MAX_MESSAGE_LENGTH);
    }

    // ------------------------------------------------------------------ MOVE x y

    @Test
    void outOfBoundsCoordinatesAreValidCommands() throws InvalidAction {
        // statement: "No move if the target is a wall, outside the map..." - the command itself is valid
        assertEquals(Point.of(-5, -7), ActionParser.parse("MOVE -5 -7", 1, P).getTarget());
        assertEquals(Point.of(999999999, 0), ActionParser.parse("MOVE 999999999 0", 1, P).getTarget());
        assertEquals(Point.of(0, 0), ActionParser.parse("MOVE -0 0", 1, P).getTarget());
        assertEquals(Point.of(7, 3), ActionParser.parse("MOVE 007 03", 1, P).getTarget());
    }

    @Test
    void farAwayCoordinatesThatFitAnIntAreOutsideTheMapNotInvalid() throws InvalidAction {
        // "No move if the target is a wall, outside the map, unreachable or the robot's own square."
        assertEquals(Point.of(1_000_000_000, 0), ActionParser.parse("MOVE 1000000000 0", 1, P).getTarget());
        assertEquals(Point.of(0, Integer.MAX_VALUE), ActionParser.parse("MOVE 0 2147483647", 1, P).getTarget());
    }

    @ParameterizedTest
    @ValueSource(strings = {"MOVE 1", "MOVE 1 -", "MOVE - 1", "MOVE 1,2", "MOVE (1 2)", "MOVE 1 2.0", "MOVE 0x1 2",
            "MOVE 1e2 3", "MOVE -- 1"})
    void malformedCoordinatesAreInvalid(String input) {
        assertThrows(InvalidAction.class, () -> ActionParser.parse(input, 3, P));
    }

    // ------------------------------------------------------------------ BOMB fuse

    @Test
    void fuseWithLeadingZerosIsAccepted() throws InvalidAction {
        assertEquals(7, ActionParser.parse("BOMB UP 007", 2, A).getFuse());
        assertEquals(7, ActionParser.parse("BOMB UP 0000000000007", 2, A).getFuse());
        assertEquals(999999999, ActionParser.parse("BOMB UP 999999999", 2, A).getFuse());
        assertEquals(Rules.MIN_FUSE, ActionParser.parse("BOMB UP 1", 2, A).getFuse());
    }

    @Test
    void anyPositiveIntFuseIsAccepted() throws InvalidAction {
        // "Optional fuse, a positive integer"
        assertEquals(1_000_000_000, ActionParser.parse("BOMB UP 1000000000", 2, A).getFuse());
        assertEquals(Integer.MAX_VALUE, ActionParser.parse("BOMB UP 2147483647", 2, A).getFuse());
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOMB UP 2147483648", "BOMB UP 02147483648", "BOMB UP 99999999999999999999"})
    void positiveIntegerTooBigForAnIntIsAnInvalidFuse(String input) {
        // like MOVE with too big coordinates
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse(input, 2, A));
        assertTrue(error.getMessage().contains("fuse"), error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOMB UP +", "BOMB UP -", "BOMB UP x3", "BOMB UP .5", "BOMB UP -x", "BOMB UP +3",
            "BOMB UP +0", "BOMB UP -0", "BOMB UP 0", "BOMB UP 00", "BOMB UP -1", "BOMB UP 2.", "BOMB UP 1e3",
            "BOMB UP 3abc", "BOMB UP 1.5", "BOMB UP hello"})
    void wordThatIsNotAPositiveIntegerIsTheMessage(String input) throws InvalidAction {
        // statement: "The first word after dir is the fuse if it is a positive integer; otherwise it is part of
        // the text displayed above the robot"
        Action action = ActionParser.parse(input, 2, A);
        assertEquals(Rules.NO_FUSE, action.getFuse());
        assertEquals(input.split(" ")[2], action.getMessage());
    }

    // ------------------------------------------------------------------ roles and leagues

    @Test
    void everyCommandOfTheStatementIsAcceptedExactlyWhereItIsAvailable() {
        String[] commands = {"WAIT", "MOVE UP", "MOVE 1 1", "DASH UP", "BOMB UP", "BOMB UP 2", "SWAP 0"};
        for (int league = 1; league <= 3; league++) {
            for (Role role : Role.values()) {
                for (String command : commands) {
                    ActionType type = ActionType.fromString(command.split(" ")[0]).orElseThrow();
                    boolean expected = type.isAvailableFor(league, role);
                    boolean statement = statementAllows(type, league, role);
                    assertEquals(statement, expected, type + " " + role + " league " + league);
                    try {
                        ActionParser.parse(command, league, role);
                        assertTrue(expected, command + " accepted for " + role + " in league " + league);
                    } catch (InvalidAction e) {
                        assertTrue(!expected, command + " refused for " + role + " in league " + league + ": "
                                + e.getMessage());
                    }
                }
            }
        }
    }

    /** Wood 3 (1): painters WAIT/MOVE, attackers + DASH. Wood 2 (2): attackers + BOMB/SWAP, painters + DASH. */
    private static boolean statementAllows(ActionType type, int league, Role role) {
        switch (type) {
            case WAIT:
            case MOVE:
                return true;
            case DASH:
                return role == Role.ATTACKER || league >= 2;
            default:
                return role == Role.ATTACKER && league >= 2;
        }
    }

    @Test
    void wrongRoleErrorWinsOverMissingParameters() {
        // a painter sending "BOMB" with nothing else: the role error is the useful one
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse("BOMB", 3, P));
        assertTrue(error.getMessage().startsWith("A painter cannot use BOMB"), error.getMessage());
    }

    @Test
    void errorMessagesQuoteLongInputShortened() {
        String garbage = "Z".repeat(10_000);
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse(garbage, 3, A));
        assertTrue(error.getMessage().length() < 300, "message length " + error.getMessage().length());
        error = assertThrows(InvalidAction.class, () -> ActionParser.parse("MOVE " + garbage, 3, A));
        assertTrue(error.getMessage().length() < 300, "message length " + error.getMessage().length());
    }

    // ------------------------------------------------------------------ fuzz

    private static final String[] WORDS = {"WAIT", "MOVE", "DASH", "BOMB", "SWAP", "wait", "move", "UP", "down", "Left",
            "RIGHT", "0", "1", "-1", "+2", "3", "17", "-0", "999999999", "9999999999", "2147483648", "-2147483649",
            "1.5", "x", "", " ", "\t", "é", "😀", "\u0000", " ", "#", "--", "+", "-", "null", "PAINT",
            "\\", "\"", "<b>", "%s", "{}"};

    @Test
    void randomLinesEitherParseOrAreInvalidAndValidOnesRoundTrip() {
        Random random = new Random(42);
        for (int i = 0; i < 200_000; i++) {
            StringBuilder line = new StringBuilder();
            int words = random.nextInt(6);
            for (int w = 0; w < words; w++) {
                if (w > 0 || random.nextBoolean()) {
                    line.append(random.nextInt(8) == 0 ? "  " : " ");
                }
                line.append(WORDS[random.nextInt(WORDS.length)]);
            }
            int league = 1 + random.nextInt(3);
            Role role = random.nextBoolean() ? P : A;
            Action action;
            try {
                action = ActionParser.parse(line.toString(), league, role);
            } catch (InvalidAction e) {
                assertNotNull(e.getMessage());
                continue;
            } catch (RuntimeException e) {
                fail("'" + line + "' (league " + league + ", " + role + ") threw " + e);
                return;
            }
            assertTrue(action.getType().isAvailableFor(league, role), line.toString());
            if (action.getMessage() != null) {
                assertTrue(action.getMessage().length() <= Action.MAX_MESSAGE_LENGTH);
            }
            if (action.getFuse() != Rules.NO_FUSE) {
                assertTrue(action.getFuse() >= Rules.MIN_FUSE, line.toString());
            }
            try {
                Action again = ActionParser.parse(action.instruction(), league, role);
                assertEquals(action.getType(), again.getType(), line.toString());
                assertEquals(action.getDirection(), again.getDirection(), line.toString());
                assertEquals(action.getTarget(), again.getTarget(), line.toString());
                assertEquals(action.getFuse(), again.getFuse(), line.toString());
            } catch (InvalidAction e) {
                fail("canonical form '" + action.instruction() + "' of '" + line + "' is invalid: " + e.getMessage());
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"MOVE 72057594037927936 -17592186044416", "MOVE 2147483648 0", "MOVE 0 -2147483649"})
    void aCoordinateTooBigHasItsOwnErrorMessage(String command) {
        InvalidAction error = assertThrows(InvalidAction.class, () -> ActionParser.parse(command, 3, Role.PAINTER));
        assertTrue(error.getMessage().contains("does not fit into a 32-bit integer"), error.getMessage());
    }
}
