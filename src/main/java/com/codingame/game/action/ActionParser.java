package com.codingame.game.action;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import com.codingame.game.model.Role;
import com.codingame.game.model.Rules;
import java.util.Arrays;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Parses the output lines of the players into {@link Action}s.
 *
 * <p>Keywords are case insensitive and extra spaces are tolerated. Anything after the parameters
 * is an optional message displayed above the robot in the viewer (truncated to
 * {@link Action#MAX_MESSAGE_LENGTH} characters). The optional fuse of BOMB is the third word when
 * it starts like a number (a digit, or a sign followed by a digit): it must then be an integer of
 * at least {@link Rules#MIN_FUSE}, otherwise the command is invalid. Any other third word starts
 * the message.
 */
public final class ActionParser {

    private static final Pattern COORDINATE = Pattern.compile("-?\\d{1,10}");
    private static final Pattern NUMBER_LIKE = Pattern.compile("[-+]?\\d.*");
    private static final Pattern FUSE = Pattern.compile("\\+?\\d{1,10}");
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
            throw new InvalidAction("a " + role + " cannot use " + type + ". " + expected(league, role));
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
                return Action.swap(message(words, 1));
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
        if (words.length < 3 || !isInt(COORDINATE, words[1]) || !isInt(COORDINATE, words[2])) {
            throw new InvalidAction("Invalid MOVE parameters '" + quote(String.join(" ", words))
                    + "'. Expected MOVE <direction> or MOVE <x> <y> with integer coordinates");
        }
        Point target = Point.of(Integer.parseInt(words[1]), Integer.parseInt(words[2]));
        return Action.moveTo(target, message(words, 3));
    }

    /** {@code BOMB direction [fuse]}. */
    private static Action parseBomb(String[] words) throws InvalidAction {
        Direction direction = direction(words, ActionType.BOMB);
        boolean hasFuse = words.length >= 3 && NUMBER_LIKE.matcher(words[2]).matches();
        if (!hasFuse) {
            return Action.bomb(direction, Rules.NO_FUSE, message(words, 2));
        }
        return Action.bomb(direction, parseFuse(words[2]), message(words, 3));
    }

    private static int parseFuse(String word) throws InvalidAction {
        int fuse = isInt(FUSE, word) ? Integer.parseInt(word.replace("+", "")) : 0;
        if (fuse < Rules.MIN_FUSE) {
            throw new InvalidAction("Invalid fuse '" + quote(word) + "' for BOMB. Expected an integer of at least "
                    + Rules.MIN_FUSE + " (BOMB <direction> [fuse])");
        }
        return fuse;
    }

    /** {@code word} has the shape of {@code pattern} and fits a 32-bit integer. */
    private static boolean isInt(Pattern pattern, String word) {
        if (!pattern.matcher(word).matches()) {
            return false;
        }
        long value = Long.parseLong(word.replace("+", ""));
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
