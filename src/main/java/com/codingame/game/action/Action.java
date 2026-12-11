package com.codingame.game.action;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import java.util.Arrays;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A robot command parsed from a player's output line.
 *
 * <pre>
 * WAIT [message]
 * MOVE UP|DOWN|LEFT|RIGHT [message]
 * MOVE x y [message]
 * SHOOT UP|DOWN|LEFT|RIGHT [message]     (league 3+)
 * </pre>
 *
 * Keywords are case insensitive and extra spaces are tolerated. Anything after the parameters is
 * an optional message displayed above the robot in the viewer.
 */
public final class Action {

    public static final int MAX_MESSAGE_LENGTH = 40;
    public static final Action WAIT_ACTION = new Action(ActionType.WAIT, null, null, null);

    private static final Pattern INTEGER = Pattern.compile("-?\\d{1,9}");

    private final ActionType type;
    private final Direction direction;
    private final Point target;
    private final String message;

    private Action(ActionType type, Direction direction, Point target, String message) {
        this.type = type;
        this.direction = direction;
        this.target = target;
        this.message = message;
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
        String[] args = trimmed.split("\\s+");
        Optional<ActionType> type = ActionType.fromString(args[0]);
        if (!type.isPresent()) {
            throw new InvalidAction("Unknown command '" + truncate(args[0]) + "'. " + expected(league));
        }
        if (!type.get().isAvailableIn(league)) {
            throw new InvalidAction(type.get() + " is not available in this league. " + expected(league));
        }
        switch (type.get()) {
            case MOVE:
                return parseMove(args);
            case SHOOT:
                return new Action(ActionType.SHOOT, parseDirection(args), null, message(args, 2));
            case WAIT:
            default:
                return new Action(ActionType.WAIT, null, null, message(args, 1));
        }
    }

    private static Action parseMove(String[] args) throws InvalidAction {
        if (args.length < 2) {
            throw new InvalidAction("MOVE must be followed by a direction (UP, DOWN, LEFT, RIGHT) "
                    + "or by coordinates (MOVE x y)");
        }
        Optional<Direction> direction = Direction.fromString(args[1]);
        if (direction.isPresent()) {
            return new Action(ActionType.MOVE, direction.get(), null, message(args, 2));
        }
        if (args.length < 3 || !INTEGER.matcher(args[1]).matches() || !INTEGER.matcher(args[2]).matches()) {
            throw new InvalidAction("Invalid MOVE parameters '" + truncate(String.join(" ", args))
                    + "'. Expected MOVE <direction> or MOVE <x> <y> with integer coordinates");
        }
        Point target = Point.of(Integer.parseInt(args[1]), Integer.parseInt(args[2]));
        return new Action(ActionType.MOVE, null, target, message(args, 3));
    }

    private static Direction parseDirection(String[] args) throws InvalidAction {
        if (args.length < 2) {
            throw new InvalidAction("SHOOT must be followed by a direction (UP, DOWN, LEFT, RIGHT)");
        }
        return Direction.fromString(args[1]).orElseThrow(() -> new InvalidAction(
                "Unknown direction '" + truncate(args[1]) + "' for SHOOT. Expected UP, DOWN, LEFT or RIGHT"));
    }

    private static String expected(int league) {
        String commands = Arrays.stream(ActionType.values())
                .filter(type -> type.isAvailableIn(league))
                .map(Action::syntax)
                .collect(Collectors.joining(", "));
        return "Expected one of: " + commands;
    }

    private static String syntax(ActionType type) {
        switch (type) {
            case MOVE:
                return "MOVE <direction>, MOVE <x> <y>";
            case SHOOT:
                return "SHOOT <direction>";
            case WAIT:
            default:
                return "WAIT";
        }
    }

    private static String message(String[] args, int from) {
        if (args.length <= from) {
            return null;
        }
        String msg = String.join(" ", Arrays.copyOfRange(args, from, args.length));
        return msg.length() > MAX_MESSAGE_LENGTH ? msg.substring(0, MAX_MESSAGE_LENGTH) : msg;
    }

    private static String truncate(String value) {
        return value.length() > 30 ? value.substring(0, 30) + "..." : value;
    }

    public ActionType getType() {
        return type;
    }

    /** Direction of MOVE dir and SHOOT dir, null otherwise. */
    public Direction getDirection() {
        return direction;
    }

    /** Only set for MOVE x y. */
    public Point getTarget() {
        return target;
    }

    /** Optional message to display, may be null. */
    public String getMessage() {
        return message;
    }

    /** Canonical command, without the message. */
    public String instruction() {
        if (direction != null) {
            return type + " " + direction;
        }
        if (target != null) {
            return type + " " + target.getX() + " " + target.getY();
        }
        return type.toString();
    }

    @Override
    public String toString() {
        return instruction();
    }
}
