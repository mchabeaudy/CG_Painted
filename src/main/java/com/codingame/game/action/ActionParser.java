package com.codingame.game.action;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import com.codingame.game.model.Role;
import com.codingame.game.model.Rules;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Parses the output lines of the players into {@link Action}s.
 *
 * <p>Keywords are case insensitive and extra spaces are tolerated. Anything after the parameters
 * is an optional message displayed above the robot in the viewer (truncated to
 * {@link Action#MAX_MESSAGE_LENGTH} characters). The optional fuse of BOMB is the third word when
 * it is a positive integer written with digits only (no sign; leading zeros allowed, {@code 007} is 7):
 * it must then fit a 32-bit integer, otherwise the command is invalid (like MOVE with too big
 * coordinates). Any other third word ({@code +3}, {@code 0}, {@code -2}, {@code 3x}, {@code 1.5},
 * {@code hello}) starts the message.
 */
public final class ActionParser {

    private static final Pattern INTEGER = Pattern.compile("-?\\d+");
    /** An integer of at most 10 digits, leading zeros aside: it fits a long. */
    private static final Pattern SHORT_INTEGER = Pattern.compile("-?0*\\d{1,10}");
    /** Digits only, not all zeros: a positive integer without sign. */
    private static final Pattern FUSE = Pattern.compile("0*[1-9]\\d*");
    private static final int MAX_QUOTED_LENGTH = 30;

    private ActionParser() {
    }

    /**
     * Parses one output line.
     *
     * @param league level of the league: commands that are not available yet are invalid
     * @param role role of the robot's player: painters may not BOMB or SWAP, and DASH only from league 2
     * @throws InvalidAction with a message explaining what is wrong
     */
    public static Action parse(String input, int league, Role role) throws InvalidAction {
        String trimmed = input == null ? "" : input.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidAction("Empty command. " + expected(league, role));
        }
        String[] words = trimmed.split("\\s+");
        ActionType type = ActionType.fromString(words[0]).orElseThrow(() ->
                new InvalidAction("Unknown command '" + quote(words[0]) + "'. " + expected(league, role)));
        if (!type.isAllowedFor(role)) {
            throw new InvalidAction("A " + role.name().toLowerCase(Locale.ROOT) + " cannot use " + type + ". "
                    + expected(league, role));
        }
        if (!type.isAvailableFor(league, role)) {
            throw new InvalidAction(type + " is not available in this league. " + expected(league, role));
        }
        switch (type) {
            case MOVE:
                return parseMove(words);
            case BOMB:
                return parseBomb(words);
            case DASH:
                return Action.dash(direction(words, type), message(words, 2));
            case SWAP:
                return parseSwap(words);
            case WAIT:
            default:
                return Action.waitAction(message(words, 1));
        }
    }

    /** The direction that must follow the keyword. */
    private static Direction direction(String[] words, ActionType type) throws InvalidAction {
        if (words.length < 2) {
            throw new InvalidAction(type + " must be followed by a direction (UP, DOWN, LEFT, RIGHT)");
        }
        return Direction.fromString(words[1]).orElseThrow(() -> new InvalidAction(
                "Unknown direction '" + quote(words[1]) + "' for " + type + ". Expected UP, DOWN, LEFT or RIGHT"));
    }

    /** {@code MOVE direction} or {@code MOVE x y}. */
    private static Action parseMove(String[] words) throws InvalidAction {
        if (words.length < 2) {
            throw new InvalidAction("MOVE must be followed by a direction (UP, DOWN, LEFT, RIGHT) "
                    + "or by coordinates (MOVE x y)");
        }
        Optional<Direction> direction = Direction.fromString(words[1]);
        if (direction.isPresent()) {
            return Action.move(direction.get(), message(words, 2));
        }
        if (words.length < 3 || !INTEGER.matcher(words[1]).matches() || !INTEGER.matcher(words[2]).matches()) {
            throw new InvalidAction("Invalid MOVE parameters '" + quote(String.join(" ", words))
                    + "'. Expected MOVE <dir> or MOVE <x> <y> with integer coordinates");
        }
        for (String coordinate : new String[] {words[1], words[2]}) {
            if (!fitsInt(coordinate)) {
                throw new InvalidAction("Invalid coordinate '" + quote(coordinate) + "' for MOVE: it does not fit into "
                        + "a 32-bit integer (" + Integer.MIN_VALUE + " to " + Integer.MAX_VALUE + ")");
            }
        }
        Point target = Point.of(Integer.parseInt(words[1]), Integer.parseInt(words[2]));
        return Action.moveTo(target, message(words, 3));
    }

    /** {@code BOMB direction [fuse]}. */
    private static Action parseBomb(String[] words) throws InvalidAction {
        Direction direction = direction(words, ActionType.BOMB);
        boolean hasFuse = words.length >= 3 && FUSE.matcher(words[2]).matches();
        if (!hasFuse) {
            return Action.bomb(direction, Rules.NO_FUSE, message(words, 2));
        }
        return Action.bomb(direction, parseFuse(words[2]), message(words, 3));
    }

    /** {@code SWAP robotId}: any 32-bit integer; the game decides whether it is a robot to swap with. */
    private static Action parseSwap(String[] words) throws InvalidAction {
        if (words.length < 2 || !INTEGER.matcher(words[1]).matches() || !fitsInt(words[1])) {
            throw new InvalidAction((words.length < 2 ? "SWAP must be followed by a robot id"
                    : "Invalid robot id '" + quote(words[1]) + "' for SWAP")
                    + ". Expected SWAP <robotId> with the id of an ally painter robot");
        }
        return Action.swap(Integer.parseInt(words[1]), message(words, 2));
    }

    /** A positive integer (see {@link #FUSE}) that must fit a 32-bit integer. */
    private static int parseFuse(String word) throws InvalidAction {
        String digits = word.replaceFirst("^0+", "");
        if (digits.length() > 10 || Long.parseLong(digits) > Integer.MAX_VALUE) {
            throw new InvalidAction("Invalid fuse '" + quote(word) + "' for BOMB: too big. Expected an integer from "
                    + Rules.MIN_FUSE + " to " + Integer.MAX_VALUE + " (BOMB <dir> [fuse])");
        }
        return Integer.parseInt(digits);
    }

    /** {@code integer}, a word that matches {@link #INTEGER}, fits into a 32-bit integer. */
    private static boolean fitsInt(String integer) {
        if (!SHORT_INTEGER.matcher(integer).matches()) {
            return false;
        }
        long value = Long.parseLong(integer);
        return value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE;
    }

    /** "Expected one of: ..." with the commands of the league and the role. */
    private static String expected(int league, Role role) {
        return "Expected one of: " + Arrays.stream(ActionType.values())
                .filter(type -> type.isAvailableFor(league, role))
                .map(ActionType::getSyntax)
                .collect(Collectors.joining(", "));
    }

    /** The words from index {@code from}, or null when there are none. */
    private static String message(String[] words, int from) {
        if (words.length <= from) {
            return null;
        }
        String message = String.join(" ", Arrays.copyOfRange(words, from, words.length));
        return truncate(message, Action.MAX_MESSAGE_LENGTH);
    }

    /** A piece of the player's output, shortened to be quoted in an error message. */
    private static String quote(String value) {
        return value.codePointCount(0, value.length()) > MAX_QUOTED_LENGTH ? truncate(value, MAX_QUOTED_LENGTH) + "..." : value;
    }

    /** The first {@code max} characters of {@code text}, never cutting a character (emoji...) in half. */
    private static String truncate(String text, int max) {
        if (text.codePointCount(0, text.length()) <= max) {
            return text;
        }
        return text.substring(0, text.offsetByCodePoints(0, max));
    }
}
