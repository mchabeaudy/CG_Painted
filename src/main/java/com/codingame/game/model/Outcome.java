package com.codingame.game.model;

/**
 * What happened to a robot when its action was resolved. Used by the viewer to animate the turn
 * and by the referee to build the game summary.
 */
public final class Outcome {

    public enum Type {
        /** WAIT, or a MOVE x y on the robot's own square / unreachable destination. */
        IDLE,
        MOVED,
        /** The action could not be performed (wall, robot, box, nothing to push...). */
        BLOCKED,
        TELEPORTED,
        PUSHED,
        PULLED
    }

    private final Type type;
    private final Robot robot;
    private final Point from;
    private final Point to;
    private final Direction direction;
    private final Box box;
    private final Point boxFrom;
    private final String reason;

    private Outcome(Type type, Robot robot, Point from, Point to, Direction direction, Box box,
            Point boxFrom, String reason) {
        this.type = type;
        this.robot = robot;
        this.from = from;
        this.to = to;
        this.direction = direction;
        this.box = box;
        this.boxFrom = boxFrom;
        this.reason = reason;
    }

    public static Outcome idle(Robot robot) {
        return new Outcome(Type.IDLE, robot, robot.getPosition(), robot.getPosition(), null, null, null, null);
    }

    public static Outcome blocked(Robot robot, Direction direction, String reason) {
        return new Outcome(Type.BLOCKED, robot, robot.getPosition(), robot.getPosition(), direction, null, null,
                reason);
    }

    public static Outcome moved(Robot robot, Point from, Direction direction) {
        return new Outcome(Type.MOVED, robot, from, robot.getPosition(), direction, null, null, null);
    }

    public static Outcome teleported(Robot robot, Point from) {
        return new Outcome(Type.TELEPORTED, robot, from, robot.getPosition(), null, null, null, null);
    }

    public static Outcome pushed(Robot robot, Point from, Direction direction, Box box, Point boxFrom) {
        return new Outcome(Type.PUSHED, robot, from, robot.getPosition(), direction, box, boxFrom, null);
    }

    public static Outcome pulled(Robot robot, Point from, Direction direction, Box box, Point boxFrom) {
        return new Outcome(Type.PULLED, robot, from, robot.getPosition(), direction, box, boxFrom, null);
    }

    public Type getType() {
        return type;
    }

    public Robot getRobot() {
        return robot;
    }

    public Point getFrom() {
        return from;
    }

    public Point getTo() {
        return to;
    }

    public Direction getDirection() {
        return direction;
    }

    public Box getBox() {
        return box;
    }

    public Point getBoxFrom() {
        return boxFrom;
    }

    public String getReason() {
        return reason;
    }
}
