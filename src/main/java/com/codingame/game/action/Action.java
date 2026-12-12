package com.codingame.game.action;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import com.codingame.game.model.Rules;

/**
 * A robot command, parsed from a player's output line by {@link ActionParser}.
 *
 * <pre>
 * WAIT [message]
 * MOVE UP|DOWN|LEFT|RIGHT [message]
 * MOVE x y [message]
 * PAINT [message]
 * BOMB UP|DOWN|LEFT|RIGHT [fuse] [message]      (league 2+)
 * </pre>
 */
public final class Action {

    public static final int MAX_MESSAGE_LENGTH = 40;
    public static final Action WAIT_ACTION = waitAction(null);
    /** Value of {@link #getFuse()} when no fuse is given. */
    public static final int NO_FUSE = Rules.NO_FUSE;

    private final ActionType type;
    private final Direction direction;
    private final Point target;
    private final int fuse;
    private final String message;

    private Action(ActionType type, Direction direction, Point target, int fuse, String message) {
        this.type = type;
        this.direction = direction;
        this.target = target;
        this.fuse = fuse;
        this.message = message;
    }

    static Action waitAction(String message) {
        return new Action(ActionType.WAIT, null, null, NO_FUSE, message);
    }

    static Action paint(String message) {
        return new Action(ActionType.PAINT, null, null, NO_FUSE, message);
    }

    static Action move(Direction direction, String message) {
        return new Action(ActionType.MOVE, direction, null, NO_FUSE, message);
    }

    static Action moveTo(Point target, String message) {
        return new Action(ActionType.MOVE, null, target, NO_FUSE, message);
    }

    static Action bomb(Direction direction, int fuse, String message) {
        return new Action(ActionType.BOMB, direction, null, fuse, message);
    }

    /**
     * Parses one output line (see {@link ActionParser}).
     *
     * @param league level of the league: commands that are not available yet are invalid
     * @throws InvalidAction with a message explaining what is wrong
     */
    public static Action parse(String input, int league) throws InvalidAction {
        return ActionParser.parse(input, league);
    }

    public ActionType getType() {
        return type;
    }

    /** Direction of MOVE dir and BOMB dir, null otherwise. */
    public Direction getDirection() {
        return direction;
    }

    /** Only set for MOVE x y. */
    public Point getTarget() {
        return target;
    }

    /** Fuse of BOMB dir n, {@link #NO_FUSE} when not given. */
    public int getFuse() {
        return fuse;
    }

    /** Optional message to display, may be null. */
    public String getMessage() {
        return message;
    }

    /** Canonical command, without the message. */
    public String instruction() {
        if (direction != null) {
            return type + " " + direction + (fuse == NO_FUSE ? "" : " " + fuse);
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
