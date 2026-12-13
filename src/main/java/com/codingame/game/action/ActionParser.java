package com.codingame.game.action;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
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

    private static final Pattern COORDINATE = Pattern.compile("-?\\d{1,9}");
    private static final Pattern NUMBER_LIKE = Pattern.compile("[-+]?\\d.*");
    private static final Pattern FUSE = Pattern.compile("\\+?\\d{1,9}");
    private static final int MAX_QUOTED_LENGTH = 30;

    private ActionParser() {
    }

    /**
     * Parses one output line.
     *
     * @param league level of the league: commands that are not available yet are invalid
     * @throws InvalidAction with a message explaining what is wrong
     */
    public static Action parse(String input, int league) throws InvalidAction {
        String trimmed = input == null ? "" : input.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidAction("Empty command. " + expected(league));
        }
        String[] words = trimmed.split("\\s+");
        ActionType type = ActionType.fromString(words[0]).orElseThrow(() ->
                new InvalidAction("Unknown command '" + quote(words[0]) + "'. " + expected(league)));
        if (!type.isAvailableIn(league)) {
            throw new InvalidAction(type + " is not available in this league. " + expected(league));
        }
        switch (type) {
            case MOVE:
                return parseMove(words);
            case PAINT:
                return Action.paint(message(words, 1));
            case BOMB:
                return parseBomb(words);
            case DASH:
            case HIT:
            case BARRIER: {
                Direction direction = words.length < 2 ? null : Direction.fromString(words[1]).orElse(null);
                if (direction == null) {
                    throw new InvalidAction(type + " must be followed by a direction (UP, DOWN, LEFT, RIGHT)");
                }
                return type == ActionType.DASH ? Action.dash(direction, message(words, 2))
                        : type == ActionType.HIT ? Action.hit(direction, message(words, 2))
                        : Action.barrier(direction, message(words, 2));
            }
            case SWAP:
                return Action.swap(message(words, 1));
            case WAIT:
            default:
                return Action.waitAction(message(words, 1));
        }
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
        if (words.length < 3 || !COORDINATE.matcher(words[1]).matches() || !COORDINATE.matcher(words[2]).matches()) {
            throw new InvalidAction("Invalid MOVE parameters '" + quote(String.join(" ", words))
                    + "'. Expected MOVE <direction> or MOVE <x> <y> with integer coordinates");
        }
        Point target = Point.of(Integer.parseInt(words[1]), Integer.parseInt(words[2]));
        return Action.moveTo(target, message(words, 3));
    }

    /** {@code BOMB direction [fuse]}. */
    private static Action parseBomb(String[] words) throws InvalidAction {
        if (words.length < 2) {
            throw new InvalidAction("BOMB must be followed by a direction (UP, DOWN, LEFT, RIGHT)");
        }
        Direction direction = Direction.fromString(words[1]).orElseThrow(() -> new InvalidAction(
                "Unknown direction '" + quote(words[1]) + "' for BOMB. Expected UP, DOWN, LEFT or RIGHT"));
        boolean hasFuse = words.length >= 3 && NUMBER_LIKE.matcher(words[2]).matches();
        if (!hasFuse) {
            return Action.bomb(direction, Rules.NO_FUSE, message(words, 2));
        }
        return Action.bomb(direction, parseFuse(words[2]), message(words, 3));
    }

    private static int parseFuse(String word) throws InvalidAction {
        int fuse = FUSE.matcher(word).matches() ? Integer.parseInt(word.replace("+", "")) : 0;
        if (fuse < Rules.MIN_FUSE) {
            throw new InvalidAction("Invalid fuse '" + quote(word) + "' for BOMB. Expected an integer of at least "
                    + Rules.MIN_FUSE + " (BOMB <direction> [fuse])");
        }
        return fuse;
    }

    /** "Expected one of: ..." with the commands of the league. */
    private static String expected(int league) {
        return "Expected one of: " + Arrays.stream(ActionType.values())
                .filter(type -> type.isAvailableIn(league))
                .map(ActionType::getSyntax)
                .collect(Collectors.joining(", "));
    }

    /** The words from index {@code from}, or null when there are none. */
    private static String message(String[] words, int from) {
        if (words.length <= from) {
            return null;
        }
        String message = String.join(" ", Arrays.copyOfRange(words, from, words.length));
        return message.length() > Action.MAX_MESSAGE_LENGTH ? message.substring(0, Action.MAX_MESSAGE_LENGTH) : message;
    }

    /** A piece of the player's output, shortened to be quoted in an error message. */
    private static String quote(String value) {
        return value.length() > MAX_QUOTED_LENGTH ? value.substring(0, MAX_QUOTED_LENGTH) + "..." : value;
    }
}
