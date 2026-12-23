package com.codingame.game.action;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import com.codingame.game.model.Rules;

/**
 * A robot command, parsed from a player's output line by {@link ActionParser#parse}.
 *
 * <pre>
 * WAIT [message]
 * MOVE UP|DOWN|LEFT|RIGHT [message]
 * MOVE x y [message]
 * DASH UP|DOWN|LEFT|RIGHT [message]             (attackers; painters from league 2)
 * BOMB UP|DOWN|LEFT|RIGHT [fuse] [message]      (attackers, league 2+)
 * SWAP robotId [message]                        (attackers, league 2+)
 * </pre>
 */
public final class Action {

    public static final int MAX_MESSAGE_LENGTH = 40;
    public static final int NO_ROBOT = -1;
    public static final Action WAIT_ACTION = waitAction(null);

    private final ActionType type;
    private final Direction direction;
    private final Point target;
    private final int fuse;
    private final int robotId;
    private final String message;

    private Action(ActionType type, Direction direction, Point target, int fuse, int robotId, String message) {
        this.type = type;
        this.direction = direction;
        this.target = target;
        this.fuse = fuse;
        this.robotId = robotId;
        this.message = message;
    }

    static Action waitAction(String message) {
        return new Action(ActionType.WAIT, null, null, Rules.NO_FUSE, NO_ROBOT, message);
    }

    static Action move(Direction direction, String message) {
        return new Action(ActionType.MOVE, direction, null, Rules.NO_FUSE, NO_ROBOT, message);
    }

    static Action moveTo(Point target, String message) {
        return new Action(ActionType.MOVE, null, target, Rules.NO_FUSE, NO_ROBOT, message);
    }

    static Action bomb(Direction direction, int fuse, String message) {
        return new Action(ActionType.BOMB, direction, null, fuse, NO_ROBOT, message);
    }

    static Action dash(Direction direction, String message) {
        return new Action(ActionType.DASH, direction, null, Rules.NO_FUSE, NO_ROBOT, message);
    }

    static Action swap(int robotId, String message) {
        return new Action(ActionType.SWAP, null, null, Rules.NO_FUSE, robotId, message);
    }

    public ActionType getType() {
        return type;
    }

    /** Direction of MOVE dir, DASH dir and BOMB dir, null otherwise. */
    public Direction getDirection() {
        return direction;
    }

    /** Only set for MOVE x y. */
    public Point getTarget() {
        return target;
    }

    /** Fuse of BOMB dir n, {@link Rules#NO_FUSE} when not given. */
    public int getFuse() {
        return fuse;
    }

    /** Robot named by SWAP robotId (any integer the player wrote), {@link #NO_ROBOT} for the other commands. */
    public int getRobotId() {
        return robotId;
    }

    /** Optional message to display, may be null. */
    public String getMessage() {
        return message;
    }

    /** Canonical command, without the message. */
    public String instruction() {
        if (direction != null) {
            return type + " " + direction + (fuse == Rules.NO_FUSE ? "" : " " + fuse);
        }
        if (target != null) {
            return type + " " + target.getX() + " " + target.getY();
        }
        return type == ActionType.SWAP ? type + " " + robotId : type.toString();
    }

    @Override
    public String toString() {
        return instruction();
    }
}
